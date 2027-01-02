#!/usr/bin/env python3
"""单字候选全量审计（0.1.3.2）：词库里有词组读音但单字候选缺失的字有多少。

口径（可复现）：合并 lexicon/cedict/unihan/boost 四源（同键取最大词频，
与 Lexicon.load 一致），按音节统计单字行；再按旧路径的截断上限算
「无全量保底时必然漏掉」的单字数：
- 全键多音节输入：分段单字只取每个音节前 10 名（prefixCandidates.take(10)），
  且整体还受 60 条候选上限截断；
- 九键多音节输入：分段单字只按码长取前 8 名（singleCharsByT9.take(8)），
  同样受 60 条上限截断。
输出：音节数、单字总数、超过上限的音节数与漏字数、缺失集中的音节、样例。
这给出的是「旧路径无保底时的缺失下界」；精确可达性以 SinglesExpandTest
真实词库逐音节断言为准（修复后：每个音节首段为它时单字全部可达）。
"""
import collections
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets"
T9 = {}
for letters, d in [("abc", "2"), ("def", "3"), ("ghi", "4"), ("jkl", "5"),
                   ("mno", "6"), ("pqrs", "7"), ("tuv", "8"), ("wxyz", "9")]:
    for ch in letters:
        T9[ch] = d

def t9code(py):
    return "".join(T9.get(c, c) for c in py)

def main():
    merged = {}
    for fn in ["lexicon.tsv", "cedict.tsv", "unihan.tsv", "boost.tsv"]:
        for line in (ROOT / fn).read_text(encoding="utf-8").splitlines():
            parts = line.split("\t")
            if len(parts) < 3:
                continue
            try:
                freq = int(parts[2].strip())
            except ValueError:
                continue
            key = (parts[0], parts[1])
            if key not in merged or freq > merged[key]:
                merged[key] = freq
    by_syl = collections.defaultdict(list)
    by_code = collections.defaultdict(list)
    for (py, w), f in merged.items():
        if len(w) == 1:  # codepoint 数（代理对在 Python 里也是 1）
            by_syl[py].append((w, f))
            by_code[t9code(py)].append((w, f, py))
    for v in by_syl.values():
        v.sort(key=lambda x: -x[1])
    for v in by_code.values():
        v.sort(key=lambda x: -x[1])

    total_syl = len(by_syl)
    total_singles = sum(len(v) for v in by_syl.values())
    syl_over10 = {p: v for p, v in by_syl.items() if len(v) > 10}
    miss_full = sum(len(v) - 10 for v in syl_over10.values())
    code_over8 = {c: v for c, v in by_code.items() if len(v) > 8}
    miss_t9 = sum(len(v) - 8 for v in code_over8.values())

    print(f"合并词条 {len(merged)}，单字 {total_singles}，有单字的音节 {total_syl}")
    print(f"全键旧口径（每音节保底 10）：超过的音节 {len(syl_over10)}，"
          f"必然漏掉的单字至少 {miss_full}")
    print(f"九键旧口径（每码保底 8）：超过的码 {len(code_over8)}，"
          f"必然漏掉的单字至少 {miss_t9}")
    worst = sorted(syl_over10.items(), key=lambda kv: -len(kv[1]))[:10]
    print("缺失最集中的音节（音节: 单字数, 超出10的样例字）:")
    for py, v in worst:
        print(f"  {py}: {len(v)} 字, 超出部分样例 {[w for w, _ in v[10:15]]}")
    zheng = by_syl.get("zheng", [])
    rank = next((i for i, (w, _) in enumerate(zheng) if w == "整"), None)
    print(f"zheng 单字 {len(zheng)} 个，「整」词频序第 {(rank + 1) if rank is not None else '无'} 位"
          f"（词频 {dict(zheng).get('整')}），旧路径分段只保底前 10 名且受 60 条上限，"
          f"「整」实测被挤出展开候选（见 SinglesExpandTest 修复前复现）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
