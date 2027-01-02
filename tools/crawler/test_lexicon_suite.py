from __future__ import annotations

import json
import re
from dataclasses import dataclass
from pathlib import Path

import pytest

import lexicon_suite as ls

RIME_LINE_RE = re.compile(r"^([^\t\r\n]+)\t([a-z]+(?: [a-z]+)*)\t(\d+)$")


@dataclass
class DummyEntry:
    word: str
    weight: int


def test_filter_and_variant_normalization() -> None:
    filt = ls.LexiconFilter(
        stopwords={"点击"},
        whitelist={"点击"},
        variant_map={"昇": "升", "峯": "峰"},
    )
    assert filt.normalize_text("昇華峯") == "升華峰"
    assert filt.is_valid_term("点击") is True
    assert filt.is_valid_term("桂枝汤") is True
    assert filt.is_valid_term("面") is False  # below min_len
    assert filt.is_valid_term("a") is False


def test_normalize_and_incremental_merge(tmp_path: Path) -> None:
    weights = ls.normalize_weights({"高频词": 500, "面": 1}, rare_floor_weight=400)
    assert weights["高频词"] == 10000
    assert weights["面"] >= 400

    state_path = tmp_path / "state.json"
    store = ls.IncrementalLexiconStore(state_path)
    s1 = store.merge(weights, {"高频词": 500, "面": 1}, source_tag="src_a")
    assert s1["added"] == 2
    store.save()

    reloaded = ls.IncrementalLexiconStore(state_path)
    s2 = reloaded.merge({"高频词": 9000}, {"高频词": 100}, source_tag="src_a")
    assert s2["updated"] == 1
    assert reloaded.entries["高频词"].sources == ["src_a"]


def test_export_rime_format_and_mismatch(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setattr(
        ls,
        "lazy_pinyin",
        lambda word, style=None, errors=None: list(f"py{i}" for i in range(len(word))),
    )

    class FakeConverter:
        available = True

        def to_simplified(self, text: str) -> str:
            return {"長恨歌": "长恨歌"}.get(text, text)

        def to_traditional(self, text: str) -> str:
            return {"长恨歌": "長恨歌"}.get(text, text)

    monkeypatch.setattr(ls, "ScriptConverter", lambda s2t, t2s: FakeConverter())

    resolver = ls.PolyphoneResolver({"长恨歌": "chang hen ge"})
    entries = [DummyEntry("长恨歌", 9000), DummyEntry("错词", 200)]

    orig_resolve = resolver.resolve

    def fake_resolve(word: str, variants_for_lookup=(), strict_syllable_check: bool = True):
        if word in ("错词", "錯詞"):
            return ["cuo"], "mismatch"
        return orig_resolve(word, variants_for_lookup, strict_syllable_check)

    monkeypatch.setattr(resolver, "resolve", fake_resolve)

    warnings_file = tmp_path / "warnings.jsonl"
    files = ls.export_rime_dictionaries(
        entries=entries,
        out_dir=tmp_path,
        config=ls.RimeExportConfig(dict_name="jin_lexicon", script_mode="both", drop_unmapped=True),
        polyphone_resolver=resolver,
        warnings_out=warnings_file,
    )

    for path in files.values():
        text = path.read_text(encoding="utf-8")
        body_lines = [ln for ln in text.split("\n...\n", 1)[1].splitlines() if ln.strip()]
        assert len(body_lines) == 1
        assert RIME_LINE_RE.match(body_lines[0])

    assert "长恨歌\tchang hen ge\t9000" in files["simplified"].read_text(encoding="utf-8")
    assert "長恨歌\tchang hen ge\t9000" in files["traditional"].read_text(encoding="utf-8")
    assert json.loads(warnings_file.read_text(encoding="utf-8").splitlines()[0])["reason"] == "syllable_count_mismatch"


def _has_real_opencc() -> bool:
    conv = ls.ScriptConverter()
    return conv.available and conv.to_traditional("软件") != "软件"


@pytest.mark.skipif(not _has_real_opencc(), reason="需要安装可用的真实 OpenCC 简繁词典")
def test_real_opencc_and_variants(tmp_path: Path) -> None:
    conv = ls.ScriptConverter()
    assert conv.to_traditional("长恨歌") == "長恨歌"
    assert conv.to_simplified("長恨歌") == "长恨歌"

    unmapped = [
        (var, norm, conv.to_simplified(var))
        for var, norm in [("昇", "升"), ("峯", "峰"), ("喫", "吃")]
        if conv.to_simplified(var) != norm
    ]

    files = ls.export_rime_dictionaries(
        entries=[DummyEntry("长恨歌", 9500), DummyEntry("昇華", 5100)],
        out_dir=tmp_path,
        config=ls.RimeExportConfig(dict_name="opencc_smoke", script_mode="both", strict_syllable_check=False),
        polyphone_resolver=ls.PolyphoneResolver({"长恨歌": "chang hen ge", "長恨歌": "chang hen ge"}),
        warnings_out=tmp_path / "opencc_warnings.jsonl",
    )
    for path in files.values():
        lines = [ln for ln in path.read_text(encoding="utf-8").split("\n...\n", 1)[1].splitlines() if ln.strip()]
        for ln in lines:
                assert RIME_LINE_RE.match(ln)

    if unmapped:
        pytest.skip(f"当前 OpenCC 未自动归一异体字: {unmapped}")


def test_crawler_scope_and_private_addresses() -> None:
    seeds = ["https://example.com/g"]
    assert ls._in_scope("https://example.com/g/2", seeds)
    assert not ls._in_scope("https://example.com.evil.net/g", seeds)
    assert not ls._in_scope("https://example.com/other", seeds)
    assert not ls._is_public("127.0.0.1")
    assert not ls._is_public("169.254.169.254")
