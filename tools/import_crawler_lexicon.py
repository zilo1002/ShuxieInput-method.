#!/usr/bin/env python3
"""把爬虫词库（lexicon_suite.py 的产出）转进舒写原生词库。

输入支持三种真实产出格式（自动按扩展名识别）：
  - Rime 词典：jin_lexicon.simp.dict.yaml（词\\t空格分开的拼音\\t权重）
  - CSV：merged_lexicon.csv（列 word,pinyin,weight，pinyin 为空格分开）
  - JSON 状态：lexicon_state.json（entries[].word/weight，可选 pinyin；
    无 pinyin 时需本机装 pypinyin 才能生成，否则该条跳过并计数）

舒写原生格式（见 engine/Lexicon.kt 的 Lexicon.load）：
  assets/*.tsv 每行「无空格无声调拼音（ü 写 v）\\t词\\t词频」，
  lexicon.tsv + cedict.tsv + unihan.tsv + boost.tsv 合并、同键取最大词频。
本脚本只写 boost.tsv：新词追加到文件末尾，已有 boost 条目按词频取大更新，
在其他词库里已有但词频更高的条目也追加到 boost（加载时同键取最大即生效）。

校验（与爬虫 lexicon_suite 的口径一致）：词长 2–10 个 CJK 字符、
音节数必须等于字数（码点数）、每个音节必须在 assets/syllables.txt 中；
ü→v，音节尾声调数字剥掉。不满足的条目跳过并在汇总里计数，不静默吞掉。

词频映射：爬虫权重（normalize_weights 归一化后 10–10000）直接作词频，
钳制在 1–100000。新词不会压过 boost 里 20000+ 的常用词加权条目，
但能排在 lexicon.tsv 常规词条（词频中位约 48）之前。

用法：
  python3 tools/import_crawler_lexicon.py rime/jin_lexicon.simp.dict.yaml
  python3 tools/import_crawler_lexicon.py merged_lexicon.csv --dry-run
"""
from __future__ import annotations

import argparse
import csv
import json
import re
import sys
from pathlib import Path

CJK_RE = re.compile(
    r"^(?:[\u3007\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff"
    r"\U00020000-\U0002a6df\U0002a700-\U0002b73f"
    r"\U0002b740-\U0002b81f\U0002b820-\U0002ceaf"
    r"\U0002ceb0-\U0002ebef\U0002ec00-\U0002effb"
    r"\U00030000-\U0003134f\U00031350-\U000323af]){2,10}$"
)
LINE_RE = re.compile(r"^([^\t\r\n]+)\t([a-züv]+(?: [a-züv]+)*)\t(\d+)$")


def normalize_syllable(syl: str) -> str | None:
    s = syl.strip().lower()
    s = re.sub(r"[1-5]$", "", s)  # 剥尾声调数字（爬虫产出本来无声调，防御性处理）
    s = s.replace("ü", "v")
    if not re.fullmatch(r"[a-z]+", s or ""):
        return None
    return s


def read_tsv(path: Path) -> dict[tuple[str, str], int]:
    out: dict[tuple[str, str], int] = {}
    if not path.exists():
        return out
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) != 3:
            continue
        try:
            freq = int(parts[2].strip())
        except ValueError:
            continue
        key = (parts[0].strip(), parts[1].strip())
        if freq > out.get(key, -1):
            out[key] = freq
    return out


def parse_rime_yaml(text: str) -> list[tuple[str, str, int]]:
    rows = []
    for line in text.splitlines():
        m = LINE_RE.match(line.strip())
        if not m:
            continue
        rows.append((m.group(1).strip(), m.group(2).strip(), int(m.group(3))))
    return rows


def parse_csv(text: str) -> list[tuple[str, str, int]]:
    rows = []
    reader = csv.DictReader(text.splitlines())
    for row in reader:
        word = (row.get("word") or "").strip()
        pinyin = (row.get("pinyin") or "").strip()
        if not word or not pinyin:
            continue
        try:
            weight = int(float(row.get("weight") or 1000))
        except ValueError:
            weight = 1000
        rows.append((word, pinyin, weight))
    return rows


def parse_json_state(text: str) -> list[tuple[str, str, int]]:
    data = json.loads(text)
    entries = data.get("entries", []) if isinstance(data, dict) else []
    rows = []
    lazy_pinyin = None
    for e in entries:
        word = str(e.get("word", "")).strip()
        if not word:
            continue
        pinyin = str(e.get("pinyin", "")).strip()
        if not pinyin:
            if lazy_pinyin is None:
                try:
                    from pypinyin import Style, lazy_pinyin as _lp  # type: ignore

                    lazy_pinyin = lambda w: " ".join(_lp(w, style=Style.NORMAL))  # noqa: E731
                except ImportError:
                    lazy_pinyin = False  # type: ignore
            if not lazy_pinyin:
                continue
            pinyin = lazy_pinyin(word)  # type: ignore[misc]
        try:
            weight = int(e.get("weight", 1000))
        except (TypeError, ValueError):
            weight = 1000
        rows.append((word, pinyin, weight))
    return rows


def load_rows(path: Path) -> list[tuple[str, str, int]]:
    text = path.read_text(encoding="utf-8-sig")
    name = path.name.lower()
    if name.endswith(".csv"):
        return parse_csv(text)
    if name.endswith(".json"):
        return parse_json_state(text)
    return parse_rime_yaml(text)  # .dict.yaml 及其他文本词典走 Rime 行格式


def convert(
    rows: list[tuple[str, str, int]],
    syllables: set[str],
    existing: dict[tuple[str, str], int],
    boost: dict[tuple[str, str], int],
) -> tuple[list[tuple[str, str, int]], list[tuple[str, str, int]], dict[str, int]]:
    """返回 (追加到 boost 的新行, 更新词频的 boost 行, 跳过计数)。"""
    stats = {"invalid_word": 0, "syllable_mismatch": 0, "bad_syllable": 0,
             "duplicate_not_better": 0, "input": len(rows)}
    best: dict[tuple[str, str], int] = {}
    for word, pinyin, weight in rows:
        if not CJK_RE.match(word):
            stats["invalid_word"] += 1
            continue
        syls = [normalize_syllable(s) for s in re.split(r"[\s']+", pinyin.strip()) if s.strip()]
        if any(s is None for s in syls):
            stats["bad_syllable"] += 1
            continue
        if len(syls) != len(word):  # len(word) 对扩展区字符按码点计，Python3 字符串即码点序列
            stats["syllable_mismatch"] += 1
            continue
        if any(s not in syllables for s in syls):
            stats["bad_syllable"] += 1
            continue
        freq = min(100000, max(1, int(weight)))
        joined = "".join(syls)  # type: ignore[arg-type]
        key = (joined, word)
        if freq > best.get(key, -1):
            best[key] = freq

    appends: list[tuple[str, str, int]] = []
    updates: list[tuple[str, str, int]] = []
    for (joined, word), freq in sorted(best.items(), key=lambda kv: (-kv[1], kv[0][1])):
        if (joined, word) in boost:
            if freq > boost[(joined, word)]:
                updates.append((joined, word, freq))
            else:
                stats["duplicate_not_better"] += 1
        elif freq > existing.get((joined, word), -1):
            appends.append((joined, word, freq))
        else:
            stats["duplicate_not_better"] += 1
    return appends, updates, stats


def apply_to_boost(boost_path: Path, appends, updates, dry_run: bool) -> None:
    lines = boost_path.read_text(encoding="utf-8").splitlines() if boost_path.exists() else []
    update_map = {(p, w): f for p, w, f in updates}
    out: list[str] = []
    seen: set[tuple[str, str]] = set()
    for line in lines:
        parts = line.split("\t")
        if len(parts) == 3:
            key = (parts[0].strip(), parts[1].strip())
            seen.add(key)
            if key in update_map:
                out.append(f"{key[0]}\t{key[1]}\t{update_map[key]}")
                continue
        out.append(line)
    for p, w, f in appends:
        if (p, w) not in seen:
            out.append(f"{p}\t{w}\t{f}")
    if dry_run:
        for p, w, f in updates:
            print(f"更新 boost（dry-run）: {p}\t{w}\t{f}")
        for p, w, f in appends:
            print(f"追加 boost（dry-run）: {p}\t{w}\t{f}")
        return
    boost_path.write_text("\n".join(out) + ("\n" if out else ""), encoding="utf-8")


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="爬虫词库转舒写 boost.tsv")
    ap.add_argument("input", help="jin_lexicon.simp.dict.yaml / merged_lexicon.csv / lexicon_state.json")
    ap.add_argument("--assets-dir", default=None, help="default: <repo>/app/src/main/assets")
    ap.add_argument("--dry-run", action="store_true", help="only print planned changes")
    args = ap.parse_args(argv)

    in_path = Path(args.input)
    if not in_path.exists():
        print(f"input not found: {in_path}", file=sys.stderr)
        return 2
    root = Path(__file__).resolve().parent.parent
    assets = Path(args.assets_dir) if args.assets_dir else root / "app" / "src" / "main" / "assets"
    syllable_path = assets / "syllables.txt"
    if not syllable_path.exists():
        print(f"syllables not found: {syllable_path}", file=sys.stderr)
        return 2
    syllables = {l.strip() for l in syllable_path.read_text(encoding="utf-8").splitlines() if l.strip()}

    existing: dict[tuple[str, str], int] = {}
    boost = read_tsv(assets / "boost.tsv")
    for name in ("lexicon.tsv", "cedict.tsv", "unihan.tsv", "boost.tsv"):
        for key, freq in read_tsv(assets / name).items():
            if freq > existing.get(key, -1):
                existing[key] = freq

    rows = load_rows(in_path)
    appends, updates, stats = convert(rows, syllables, existing, boost)
    apply_to_boost(assets / "boost.tsv", appends, updates, args.dry_run)
    print(
        f"input={stats['input']} new={len(appends)} boost_updated={len(updates)} "
        f"skipped_invalid_word={stats['invalid_word']} "
        f"skipped_syllable_mismatch={stats['syllable_mismatch']} "
        f"skipped_bad_syllable={stats['bad_syllable']} "
        f"skipped_duplicate_not_better={stats['duplicate_not_better']}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
