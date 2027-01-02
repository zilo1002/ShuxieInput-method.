from __future__ import annotations

import csv
import ipaddress
import json
import math
import re
import socket
import time
import unicodedata
from dataclasses import dataclass, field
from pathlib import Path
from typing import Iterable, Literal
from urllib.parse import urldefrag, urljoin, urlsplit
from urllib.robotparser import RobotFileParser

import httpx
from bs4 import BeautifulSoup
from pypinyin import Style, lazy_pinyin

from new_words import extract_words

try:
    from opencc import OpenCC # type: ignore
except ImportError: # pragma: no cover
    OpenCC = None

ScriptMode = Literal["simplified", "traditional", "both"]

CJK_TERM_RE = re.compile(
    r"^(?:[\u3007\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff"
    r"\U00020000-\U0002a6df\U0002a700-\U0002b73f"
    r"\U0002b740-\U0002b81f\U0002b820-\U0002ceaf"
    r"\U0002ceb0-\U0002ebef\U0002ec00-\U0002effb"
    r"\U00030000-\U0003134f\U00031350-\U000323af]){2,10}$"
)

DEFAULT_STOPWORDS = {
    "我们", "你们", "他们", "她们", "它们", "这个", "那个", "这样", "那样",
    "可以", "没有", "已经", "如果", "因为", "所以", "但是", "然后", "以及",
    "或者", "并且", "关于", "对于", "通过", "进行", "实现", "相关", "一些",
    "一种", "一个", "时候", "地方", "问题", "方面", "内容", "查看", "更多",
    "点击", "下载", "登录", "注册", "版权", "声明", "首页", "目录", "上一页",
}


def _write_atomic(path: Path, content: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(content, encoding="utf-8")
    tmp.replace(path)


def load_word_list(path: str | Path | None) -> set[str]:
    if not path:
        return set()
    p = Path(path)
    if not p.exists():
        return set()
    return {
        line.strip()
        for line in p.read_text(encoding="utf-8").splitlines()
        if line.strip() and not line.strip().startswith("#")
    }


@dataclass
class LexiconEntry:
    word: str
    weight: int = 1
    raw_hits: int = 0
    sources: list[str] = field(default_factory=list)
    first_seen: float = 0.0
    last_seen: float = 0.0

    def to_dict(self) -> dict:
        return {
            "word": self.word,
            "weight": self.weight,
            "raw_hits": self.raw_hits,
            "sources": self.sources,
            "first_seen": self.first_seen,
            "last_seen": self.last_seen,
        }

    @classmethod
    def from_dict(cls, data: dict) -> "LexiconEntry":
        return cls(
            word=data["word"],
            weight=int(data.get("weight", 1)),
            raw_hits=int(data.get("raw_hits", 0)),
            sources=list(data.get("sources", [])),
            first_seen=float(data.get("first_seen", 0.0)),
            last_seen=float(data.get("last_seen", 0.0)),
        )


class LexiconFilter:
    """词条清洗、生僻字保留与停用词过滤。"""

    def __init__(
        self,
        stopwords: Iterable[str] | None = None,
        whitelist: Iterable[str] | None = None,
        variant_map: dict[str, str] | None = None,
        min_len: int = 2,
        max_len: int = 10,
    ) -> None:
        self.stopwords: set[str] = set(DEFAULT_STOPWORDS)
        if stopwords:
            self.stopwords.update(w.strip() for w in stopwords if w.strip())
        self.whitelist: set[str] = {w.strip() for w in (whitelist or ()) if w.strip()}
        self.variant_map: dict[str, str] = dict(variant_map or {})
        self.min_len = min_len
        self.max_len = max_len

    def normalize_text(self, text: str) -> str:
        cleaned = unicodedata.normalize("NFKC", text)
        cleaned = re.sub(r"\s+", "", cleaned).strip()
        if self.variant_map:
            cleaned = "".join(self.variant_map.get(ch, ch) for ch in cleaned)
        return cleaned

    @staticmethod
    def has_rare_cjk(word: str) -> bool:
        for ch in word:
            cp = ord(ch)
            if cp == 0x3007 or (0x3400 <= cp <= 0x4DBF) or (0x20000 <= cp <= 0x323AF):
                return True
            if unicodedata.category(ch) == "Lo" and cp > 0x9FFF:
                return True
        return False

    def is_valid_term(self, word: str) -> bool:
        w = self.normalize_text(word)
        if not (self.min_len <= len(w) <= self.max_len):
            return False
        if w in self.whitelist:
            return True
        if w in self.stopwords:
            return False
        if not CJK_TERM_RE.match(w):
            return False
        return True


def normalize_weights(
    raw_counts: dict[str, int],
    whitelist: set[str] | None = None,
    min_weight: int = 10,
    max_weight: int = 10000,
    rare_floor_weight: int = 300, ) -> dict[str, int]:
    """对原始词频做 log1p 归一化，并为生僻字/白名单词保留底线权重。"""
    if not raw_counts:
        return {}

    whitelist = whitelist or set()
    log_vals = {w: math.log1p(cnt) for w, cnt in raw_counts.items()}
    max_log = max(log_vals.values()) or 1.0

    normalized: dict[str, int] = {}
    for word, lval in log_vals.items():
        ratio = lval / max_log
        weight = int(round(min_weight + ratio * (max_weight - min_weight)))
        if word in whitelist or LexiconFilter.has_rare_cjk(word):
            weight = max(weight, rare_floor_weight)
        normalized[word] = min(max_weight, max(min_weight, weight))
    return normalized


class IncrementalLexiconStore:
    """基于本地 JSON 的增量词库存储与合并器。"""

    def __init__(self, state_path: str | Path = "lexicon_state.json") -> None:
        self.state_path = Path(state_path)
        self.entries: dict[str, LexiconEntry] = {}
        self.load()

    def load(self) -> None:
        if not self.state_path.exists():
            return
        data = json.loads(self.state_path.read_text(encoding="utf-8"))
        for item in data.get("entries", []):
            entry = LexiconEntry.from_dict(item)
            self.entries[entry.word] = entry

    def save(self) -> None:
        payload = {
            "updated_at": time.time(),
            "entries": [e.to_dict() for e in self.entries.values()],
        }
        _write_atomic(self.state_path, json.dumps(payload, ensure_ascii=False, indent=2))

    def merge(
        self,
        incoming_weights: dict[str, int],
        raw_counts: dict[str, int],
        source_tag: str,
        decay: float = 0.85,
        blend_alpha: float = 0.65,
        max_weight: int = 10000,
    ) -> dict[str, int]:
        now = time.time()
        stats = {"added": 0, "updated": 0, "total": 0}

        for entry in self.entries.values():
            entry.weight = max(1, int(round(entry.weight * decay)))

        for word, new_w in incoming_weights.items():
            hits = raw_counts.get(word, 1)
            if word not in self.entries:
                self.entries[word] = LexiconEntry(
                    word=word,
                    weight=new_w,
                    raw_hits=hits,
                    sources=[source_tag],
                    first_seen=now,
                    last_seen=now,
                )
                stats["added"] += 1
            else:
                entry = self.entries[word]
                merged_w = int(
                    round(max(entry.weight, new_w * blend_alpha + entry.weight * (1 - blend_alpha)))
                )
                entry.weight = min(max_weight, max(1, merged_w))
                entry.raw_hits += hits
                entry.last_seen = now
                if source_tag not in entry.sources:
                    entry.sources.append(source_tag)
                stats["updated"] += 1

        stats["total"] = len(self.entries)
        return stats

    def export_csv(self, out_path: str | Path = "merged_lexicon.csv") -> None:
        ordered = sorted(self.entries.values(), key=lambda e: (-e.weight, e.word))
        path = Path(out_path)
        path.parent.mkdir(parents=True, exist_ok=True)
        tmp = path.with_suffix(path.suffix + ".tmp")
        with tmp.open("w", encoding="utf-8-sig", newline="") as f:
            writer = csv.writer(f)
            writer.writerow(["word", "pinyin", "weight", "raw_hits", "sources"])
            for entry in ordered:
                pinyin = " ".join(lazy_pinyin(entry.word, style=Style.NORMAL))
                writer.writerow([entry.word, pinyin, entry.weight,
                                 entry.raw_hits, "|".join(entry.sources)])
        tmp.replace(path)


class PolyphoneResolver:
    """多音字与词条读音覆盖器。"""

    def __init__(self, overrides: dict[str, str | list[str]] | None = None) -> None:
        self.overrides: dict[str, list[str]] = {}
        if overrides:
            for word, pinyin in overrides.items():
                self.set_override(word, pinyin)

    @classmethod
    def from_json(cls, path: str | Path | None) -> "PolyphoneResolver":
        if not path:
            return cls({})
        p = Path(path)
        if not p.exists():
            return cls({})
        raw = json.loads(p.read_text(encoding="utf-8"))
        if not isinstance(raw, dict):
            raise ValueError(f"Polyphone override file must be a JSON object: {p}")
        return cls(raw)

    def set_override(self, word: str, pinyin: str | list[str]) -> None:
        key = word.strip()
        if isinstance(pinyin, list):
            tokens = [t.strip().lower() for t in pinyin if t.strip()]
        else:
            tokens = [t.strip().lower() for t in re.split(r"[\s']+", pinyin.strip()) if t.strip()]
        if key and tokens:
            self.overrides[key] = tokens

    def resolve(
        self,
        word: str,
        variants_for_lookup: Iterable[str] = (),
        strict_syllable_check: bool = True,
    ) -> tuple[list[str] | None, str]:
        for cand in [word, *variants_for_lookup]:
            if cand in self.overrides:
                syllables = self.overrides[cand]
                if not strict_syllable_check or len(syllables) == len(word):
                    return syllables, "override"

        auto_syllables = [
            s.strip().lower()
            for s in lazy_pinyin(word, style=Style.NORMAL, errors="default")
            if s.strip()
        ]
        if strict_syllable_check and len(auto_syllables) != len(word):
            return auto_syllables, "mismatch"
        return auto_syllables, "pypinyin"


class ScriptConverter:
    """简繁转换器（基于 OpenCC，缺失时安全降级）。"""

    def __init__(self, s2t_config: str = "s2t.json", t2s_config: str = "t2s.json") -> None:
        self._s2t = None
        self._t2s = None
        if OpenCC is not None:
            # 原生 OpenCC 要 "s2t.json"，opencc-python-reimplemented 要 "s2t"（它内部自己加 .json）；
            # 两种都试，全部失败就安全降级为不可用（与本类 docstring 一致），不要因为配置名/缺字典整包崩。
            def _open(cfg: str):
                names = [cfg]
                if cfg.endswith(".json"):
                    names.append(cfg[: -len(".json")])
                for name in names:
                    try:
                        return OpenCC(name)
                    except Exception:
                        continue
                return None

            self._s2t = _open(s2t_config)
            self._t2s = _open(t2s_config)

    @property
    def available(self) -> bool:
        return self._s2t is not None and self._t2s is not None

    def to_traditional(self, text: str) -> str:
        return self._s2t.convert(text) if self._s2t else text

    def to_simplified(self, text: str) -> str:
        return self._t2s.convert(text) if self._t2s else text


@dataclass
class RimeExportConfig:
    dict_name: str = "custom_lexicon"
    version: str = "2027.01"
    sort_mode: str = "by_weight"
    script_mode: ScriptMode = "simplified"
    s2t_config: str = "s2t.json"
    t2s_config: str = "t2s.json"
    strict_syllable_check: bool = True
    drop_unmapped: bool = False


def export_rime_dictionaries(
    entries: Iterable[object],
    out_dir: str | Path = ".",
    config: RimeExportConfig | None = None,
    polyphone_resolver: PolyphoneResolver | None = None,
    warnings_out: str | Path | None = "rime_export_warnings.jsonl", ) -> dict[str, Path]:
    cfg = config or RimeExportConfig()
    resolver = polyphone_resolver or PolyphoneResolver()
    converter = ScriptConverter(cfg.s2t_config, cfg.t2s_config)

    if cfg.script_mode in ("traditional", "both") and not converter.available:
        print("[warn] opencc 未安装，繁简转换将降级为原样输出。")

    out_path = Path(out_dir)
    modes: list[Literal["simplified", "traditional"]] = (
        ["simplified", "traditional"] if cfg.script_mode == "both" else [cfg.script_mode]
    )
    buckets: dict[str, list[str]] = {m: [] for m in modes}
    seen_lines: dict[str, set[str]] = {m: set() for m in modes}
    warnings: list[dict] = []

    ordered = sorted(entries, key=lambda e: (-int(getattr(e, "weight", 1)), str(getattr(e, "word", ""))))

    for entry in ordered:
        raw_word = str(getattr(entry, "word", "")).strip()
        weight = max(1, int(getattr(entry, "weight", 1)))
        if not raw_word:
            continue

        simp_word = converter.to_simplified(raw_word)
        trad_word = converter.to_traditional(raw_word)

        for mode in modes:
            target_word = simp_word if mode == "simplified" else trad_word
            syllables, source = resolver.resolve(
                target_word,
                variants_for_lookup=[raw_word, simp_word, trad_word],
                strict_syllable_check=cfg.strict_syllable_check,
            )

            if source == "mismatch":
                warnings.append({
                    "mode": mode,
                    "word": target_word,
                    "syllables": syllables,
                    "reason": "syllable_count_mismatch",
                })
                if cfg.drop_unmapped:
                    continue

            if not syllables:
                warnings.append({
                    "mode": mode,
                    "word": target_word,
                    "reason": "empty_pinyin",
                })
                if cfg.drop_unmapped:
                    continue

            line = f"{target_word}\t{' '.join(syllables)}\t{weight}"
            if line not in seen_lines[mode]:
                seen_lines[mode].add(line)
                buckets[mode].append(line)

    written_files: dict[str, Path] = {}
    for mode, lines in buckets.items():
        suffix = "simp" if mode == "simplified" else "trad"
        dict_name = f"{cfg.dict_name}.{suffix}" if cfg.script_mode == "both" else cfg.dict_name
        header = "\n".join([
            f"# Rime dictionary ({mode})",
            "---",
            f"name: {dict_name}",
            f'version: "{cfg.version}"',
            f"sort: {cfg.sort_mode}",
            "use_preset_vocabulary: false",
            "...",
            "",
        ])
        file_path = out_path / f"{dict_name}.dict.yaml"
        _write_atomic(file_path, header + "\n".join(lines) + ("\n" if lines else ""))
        written_files[mode] = file_path

    if warnings_out and warnings:
        payload = "\n".join(json.dumps(w, ensure_ascii=False) for w in warnings) + "\n"
        _write_atomic(Path(warnings_out), payload)

    return written_files


AGENT = "LexiconSuite/3.0"
MAX_BYTES = 2_000_000
MAX_REDIRECTS = 5
BLOCKS = {"li", "dt", "dd", "p"}
BLOCK_CLASSES = {"term", "word"}
SPLIT_RE = re.compile(r"[\s,.;:!?，。；：、！？「」『』【】《》〈〉（）()\[\]{}\"'“”‘’/|·…—-]+")


def _is_public(host: str) -> bool:
    try:
        infos = socket.getaddrinfo(host, None)
        return all(ipaddress.ip_address(i[4][0].split("%")[0]).is_global for i in infos)
    except (OSError, ValueError):
        return False


def _in_scope(url: str, seeds: list[str]) -> bool:
    u = urlsplit(url)
    if u.scheme not in ("http", "https") or u.username or u.password:
        return False
    for seed in seeds:
        s = urlsplit(seed)
        base = s.path.rstrip("/")
        path = u.path or "/"
        if (u.scheme, u.netloc.lower()) == (s.scheme, s.netloc.lower()) and (
            path == base or path.startswith(base + "/")
        ):
            return True
    return False


def _fetch(client, url, allowed, delay, types=None):
    """Return (final_url, status, body, charset). Every redirect hop is checked."""
    for _ in range(MAX_REDIRECTS + 1):
        if not allowed(url):
            raise ValueError("blocked URL")
        time.sleep(delay)
        with client.stream("GET", url, headers={"User-Agent": AGENT},
                           follow_redirects=False, timeout=15.0) as resp:
            if resp.is_redirect:
                url = urldefrag(urljoin(url, resp.headers.get("location", "")))[0]
                continue
            if resp.status_code != 200:
                return url, resp.status_code, b"", None
            ctype = resp.headers.get("content-type", "").split(";")[0].strip().lower()
            if types and ctype not in types:
                raise ValueError(f"unsupported content type: {ctype}")
            body = bytearray()
            for chunk in resp.iter_bytes():
                body.extend(chunk)
                if len(body) > MAX_BYTES:
                    raise ValueError("response too large")
            return url, 200, bytes(body), resp.charset_encoding
    raise ValueError("too many redirects")


def _load_robots(client, url, delay, is_public) -> RobotFileParser:
    u = urlsplit(url)
    rp = RobotFileParser()
    same_host = lambda x: urlsplit(x).hostname == u.hostname and is_public(u.hostname)
    try:
        _, status, body, _ = _fetch(
            client, f"{u.scheme}://{u.netloc}/robots.txt", same_host, delay)
    except (httpx.HTTPError, ValueError):
        status, body = 0, b""
    if status == 200:
        rp.parse(body.decode("utf-8", errors="replace").splitlines())
    elif 400 <= status < 500 and status not in (401, 403, 429):
        rp.parse([])          # no robots.txt: allowed
    else:
        rp.disallow_all = True  # unreachable or refused: stay out
    return rp


def _is_block(tag) -> bool:
    return tag.name in BLOCKS or bool(BLOCK_CLASSES & set(tag.get("class", [])))


def crawl_terms(seed_urls, lex_filter, delay: float = 1.2, max_pages: int = 20,
                client=None, is_public=_is_public,
                texts: list[str] | None = None) -> dict[str, int]:
    seeds = [urldefrag(s)[0] for s in seed_urls]
    queue, seen, done = list(seeds), set(seeds), set()
    counts: dict[str, int] = {}
    robots: dict[tuple[str, str], RobotFileParser] = {}
    own_client = client is None
    client = client or httpx.Client(trust_env=False)

    def allowed(url: str) -> bool:
        if not _in_scope(url, seeds):
            return False
        u = urlsplit(url)
        if not is_public(u.hostname or ""):
            return False
        key = (u.scheme, u.netloc)
        if key not in robots:
            robots[key] = _load_robots(client, url, delay, is_public)
        return robots[key].can_fetch(AGENT, url)

    try:
        pages = 0
        while queue and pages < max_pages:
            url = queue.pop(0)
            if url in done:
                continue
            pages += 1
            try:
                final, status, body, charset = _fetch(
                    client, url, allowed, delay,
                    types={"text/html", "application/xhtml+xml"})
            except (httpx.HTTPError, ValueError) as exc:
                print(f"[skip] {url}: {exc}")
                continue
            if status != 200:
                print(f"[skip] {url}: HTTP {status}")
                continue
            if final in done:
                continue
            done.update({url, final})
            soup = BeautifulSoup(body, "html.parser", from_encoding=charset)

            # Collect links before removing nav/footer
            for a in soup.select("a[href]"):
                try:
                    href = urldefrag(urljoin(final, a["href"]))[0]
                    ok = _in_scope(href, seeds)
                except ValueError:
                    continue
                if ok and href not in seen:
                    seen.add(href)
                    queue.append(href)

            for tag in soup(["script", "style", "nav", "footer"]):
                tag.decompose()
            for br in soup("br"):
                br.replace_with("\n")

            # Assign each text node to its nearest block, so it counts once
            blocks: dict[int, list[str]] = {}
            for node in soup.find_all(string=True):
                parent = next((p for p in node.parents if _is_block(p)), None)
                if parent is not None:
                    blocks.setdefault(id(parent), []).append(str(node))

            for parts in blocks.values():
                text = unicodedata.normalize("NFKC", "".join(parts))
                if texts is not None:
                    texts.append(text)
                for piece in SPLIT_RE.split(text):
                    word = lex_filter.normalize_text(piece)
                    if lex_filter.is_valid_term(word):
                        counts[word] = counts.get(word, 0) + 1
    finally:
        if own_client:
            client.close()
    return counts


def run_pipeline(
    seed_urls: list[str],
    source_tag: str,
    out_dir: str | Path = "./rime_dist",
    stopwords_file: str | None = "stopwords.txt",
    whitelist_file: str | None = "domain_whitelist.txt",
    overrides_file: str | None = "polyphone_overrides.json",
    state_file: str = "lexicon_state.json",
    script_mode: ScriptMode = "both",
    max_pages: int = 200,
    known_words_file: str | None = "known_words.txt",
) -> dict[str, object]:
    stopwords = load_word_list(stopwords_file)
    whitelist = load_word_list(whitelist_file)
    lex_filter = LexiconFilter(stopwords=stopwords, whitelist=whitelist)

    texts: list[str] = []
    crawl_terms(seed_urls, lex_filter=lex_filter, max_pages=max_pages, texts=texts)
    raw_counts = extract_words(texts, lex_filter, known=load_word_list(known_words_file))
    norm_weights = normalize_weights(raw_counts, whitelist=whitelist)

    store = IncrementalLexiconStore(state_file)
    stats = store.merge(norm_weights, raw_counts, source_tag=source_tag)
    store.save()
    store.export_csv(Path(out_dir) / "merged_lexicon.csv")

    resolver = PolyphoneResolver.from_json(overrides_file)
    cfg = RimeExportConfig(dict_name="jin_lexicon", script_mode=script_mode)
    exported = export_rime_dictionaries(
        entries=store.entries.values(),
        out_dir=out_dir,
        config=cfg,
        polyphone_resolver=resolver,
        warnings_out=Path(out_dir) / "rime_export_warnings.jsonl",
    )
    return {"stats": stats, "exported": {k: str(v) for k, v in exported.items()}}


if __name__ == "__main__":
    result = run_pipeline(
        seed_urls=["https://example.com/glossary"],
        source_tag="example_glossary",
    )
    print(json.dumps(result, ensure_ascii=False, indent=2))
