#!/usr/bin/env python3
"""从 Unicode Unihan 数据库生成单字读音补充表 unihan.tsv。

来源：Unihan_Readings.txt（Unicode 15.1，Unicode 许可，见
docs/DATA_SOURCES.md）。取 kMandarin + kHanyuPinyin 两种读音字段的并集，
去声调（ü 写 v），只保留现有词库（lexicon/cedict/boost）里还没有的
（拼音, 单字）组合，词频记 1（生僻字排序靠后、展开候选可达）。

字海收录 33 万是总量（含无读音、异体、未编码等）；拼音输入法能覆盖的
是有普通话读音的汉字，Unihan 有读音的约 4.5 万字，本表即以此为目标，
不吹 33 万。

用法：python3 tools/build_unihan_data.py /path/to/Unihan_Readings.txt[.bz2]
"""
import bz2
import pathlib
import re
import sys
import unicodedata

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"


def strip_tones(py: str) -> str:
    py = py.replace("ü", "v").replace("Ü", "v")
    decomposed = unicodedata.normalize("NFD", py)
    out = "".join(c for c in decomposed if not unicodedata.combining(c))
    return out.lower()


def main() -> None:
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    path = pathlib.Path(sys.argv[1])
    opener = bz2.open if path.suffix == ".bz2" else open
    readings: dict[str, set[str]] = {}
    with opener(path, "rt", encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 3:
                continue
            code, field, value = parts[0], parts[1], parts[2]
            if field not in ("kMandarin", "kHanyuPinyin"):
                continue
            char = chr(int(code[2:], 16))
            pys = []
            if field == "kMandarin":
                pys = value.split()
            else:  # kHanyuPinyin: 10019.020:tiàn,tián ...
                for chunk in value.split():
                    if ":" in chunk:
                        pys += chunk.split(":", 1)[1].split(",")
            for py in pys:
                clean = strip_tones(py.strip())
                if re.fullmatch(r"[a-z]+", clean):
                    readings.setdefault(char, set()).add(clean)

    existing: set[tuple[str, str]] = set()
    existing_chars: set[str] = set()
    for name in ("lexicon.tsv", "cedict.tsv", "boost.tsv"):
        for line in (ASSETS / name).read_text(encoding="utf-8").splitlines():
            p = line.split("\t")
            if len(p) >= 2:
                existing.add((p[0], p[1]))
                if len(p[1]) == 1:
                    existing_chars.add(p[1])

    syllables = set(
        (ASSETS / "syllables.txt").read_text(encoding="utf-8").split()
    )
    rows = []
    new_chars = set()
    for char, pys in readings.items():
        for py in pys:
            if py not in syllables:
                continue
            if (py, char) in existing:
                continue
            rows.append((py, char))
            if char not in existing_chars:
                new_chars.add(char)
    rows.sort()
    out = ASSETS / "unihan.tsv"
    out.write_text(
        "".join(f"{py}\t{char}\t1\n" for py, char in rows), encoding="utf-8"
    )
    total_chars = existing_chars | set(readings)
    print(f"Unihan 有读音汉字: {len(readings)}")
    print(f"现有词库单字: {len(existing_chars)}")
    print(f"新增读音条目: {len(rows)}，新增汉字: {len(new_chars)}")
    print(f"合并后单字覆盖: {len(total_chars)}")
    print(f"写入 {out} ({out.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
