#!/usr/bin/env python3
"""严格后过滤：爬虫产出（rime simp yaml + merged csv）-> 可导入集。见 tools/crawler/README.md。
Rules with drop counts:
 1 existing_word  simplified word already in any Shuxie asset (any reading)
 2 length         not 2..6 codepoints
 3 edge_char      starts/ends with function char (EDGE set from new_words.discover)
 4 low_hits       raw_hits < 5 in the 50-page corpus
 5 syllable_bad   a syllable not in syllables.txt, or syllable count != word length
 6 polyphone_guess word contains a polyphonic char and is not in pypinyin phrases_dict
                  with a matching reading (tone stripped, ü->v)
Accept A: every char unambiguous (1 reading in unihan+cedict chars). Accept B: polyphone
but phrase-dict confirmed. Outputs filtered simp yaml + csv with raw_hits.
"""
import csv, json, re
from pathlib import Path
from collections import Counter, defaultdict

import argparse as _ap
_parser=_ap.ArgumentParser(description="爬虫产出严格后过滤（规则见文件头）")
_parser.add_argument("--crawl-out", default=str(Path(__file__).resolve().parent/"output"),
                     help="run_pipeline 产出目录（含 jin_lexicon.simp.dict.yaml 与 merged_lexicon.csv）")
_parser.add_argument("--assets", default=str(Path(__file__).resolve().parents[2]/"app/src/main/assets"))
_parser.add_argument("--out-dir", default=None, help="默认 <crawl-out>/filtered")
_args=_parser.parse_args()
DATA = Path(_args.crawl_out)
ASSETS = Path(_args.assets)
EDGE = set("的了是在和就也都而者与及或把被这那个吗呢吧啊又还只很更最太非常已将从为以对向往朝自之于其此该")

def norm_syl(s):
    s = re.sub(r"[1-5]$", "", s.strip().lower()).replace("ü","v").replace("ü","v")
    return s

# existing words + char readings
existing_words=set()
char_readings=defaultdict(set)
for name in ["lexicon.tsv","cedict.tsv","unihan.tsv","boost.tsv"]:
    for line in (ASSETS/name).read_text(encoding="utf-8").splitlines():
        p=line.split("\t")
        if len(p)!=3: continue
        syl,word,freq=p[0].strip(),p[1].strip(),p[2].strip()
        existing_words.add(word)
        if len(word)==1:
            char_readings[word].add(norm_syl(syl))
syllables={l.strip() for l in (ASSETS/"syllables.txt").read_text(encoding="utf-8").splitlines() if l.strip()}

# pypinyin phrase dict
from pypinyin.phrases_dict import phrases_dict as PHRASES
import unicodedata
def norm_phrase_syl(s):
    s=s.strip().lower()
    s=s.replace("ü","v")
    d=unicodedata.normalize("NFKD", s)
    out=[]; prev=""
    for ch in d:
        if unicodedata.combining(ch):
            # u + combining diaeresis -> v （吕 lǜ -> lv, 与舒写口径一致）
            if ch=="\u0308" and prev=="u":
                out[-1]="v"
            continue
        out.append(ch); prev=ch
    return "".join(out)

def phrase_confirmed(word, pinyin):
    """pypinyin phrases_dict 格式: word -> [[tone-marked syl alternatives] per char].
    逐字比对: 分配读音必须在该字短语读音集合内（去声调、ü->v）。"""
    v=PHRASES.get(word)
    if not v or len(v)!=len(word): return False
    syls=pinyin.split()
    for sub,assigned in zip(v,syls):
        opts=sub if isinstance(sub,(list,tuple)) else [sub]
        if assigned not in {norm_phrase_syl(str(o)) for o in opts}:
            return False
    return True

# simp yaml entries
entries=[]
for line in (DATA/"jin_lexicon.simp.dict.yaml").read_text(encoding="utf-8-sig").splitlines():
    m=re.match(r"^([^\t]+)\t([a-z]+(?: [a-z]+)*)\t(\d+)$", line.strip())
    if m: entries.append((m.group(1).strip(), m.group(2).strip(), int(m.group(3))))

# raw hits from csv via OpenCC t2s
from opencc import OpenCC
t2s=OpenCC("t2s")
hits={}
with open(DATA/"merged_lexicon.csv",encoding="utf-8-sig",newline="") as f:
    for row in csv.DictReader(f):
        w=t2s.convert((row.get("word") or "").strip())
        try: h=int(float(row.get("raw_hits") or 0))
        except: h=0
        hits[w]=max(hits.get(w,0),h)

drops=Counter(); accepted=[]
for word,pinyin,weight in entries:
    if word in existing_words:
        drops["existing_word"]+=1; continue
    if not (2 <= len(word) <= 6):
        drops["length"]+=1; continue
    if word[0] in EDGE or word[-1] in EDGE:
        drops["edge_char"]+=1; continue
    h=hits.get(word,0)
    if h < 5:
        drops["low_hits_lt5"]+=1; continue
    syls=pinyin.split()
    if len(syls)!=len(word) or any(s not in syllables for s in syls):
        drops["syllable_bad"]+=1; continue
    ambiguous=[c for c in word if len(char_readings.get(c,set()))!=1]
    kind=None
    if not ambiguous:
        kind="A_unambiguous"
    elif phrase_confirmed(word,pinyin):
        kind="B_phrase_dict"
    else:
        drops["polyphone_guess"]+=1; continue
    accepted.append((word,pinyin,weight,h,kind))

print("input",len(entries))
print("drops",dict(drops))
print("accepted",len(accepted))
print("kinds",Counter(k for *_,k in accepted))
accepted.sort(key=lambda x:-x[2])
print("TOP25")
for r in accepted[:25]: print(r)
print("BOTTOM10")
for r in accepted[-10:]: print(r)

outdir=Path(_args.out_dir) if _args.out_dir else DATA/"filtered"; outdir.mkdir(parents=True,exist_ok=True)
with open(outdir/"jin_lexicon.simp.filtered.dict.yaml","w",encoding="utf-8") as f:
    f.write("# Rime dictionary (simplified) - filtered crawl import set\n---\nname: jin_lexicon.simp\nversion: \"0.1.2.8\"\nsort: by_weight\nuse_preset_vocabulary: false\n...\n")
    for w,p,wt,h,k in accepted:
        f.write(f"{w}\t{p}\t{wt}\n")
with open(outdir/"merged_lexicon.filtered.csv","w",encoding="utf-8",newline="") as f:
    wtr=csv.writer(f); wtr.writerow(["word","pinyin","weight","raw_hits","sources","accept_kind"])
    for w,p,wt,h,k in accepted:
        wtr.writerow([w,p,wt,h,"zh_wiki_filtered",k])
Path(outdir/"filter_stats.json").write_text(json.dumps({"input":len(entries),"drops":dict(drops),"accepted":len(accepted),"kinds":dict(Counter(k for *_,k in accepted))},ensure_ascii=False,indent=2),encoding="utf-8")
print("wrote", outdir)
