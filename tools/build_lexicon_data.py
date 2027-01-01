#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""舒写词库数据补全脚本（0.1.1.4）。

根因：原 lexicon.tsv 的词条拼音是按单字首选读音拼的，多音字词拼音系统性错误
（重庆=zhongqing、了解=lejie、音乐=yinle、成都=chengdou……），
用户按正确拼音打就识别不到。本脚本用授权清晰的数据源补正并扩充：

1. CC-CEDICT（CC BY-SA 4.0，MDBG 发布，125714 条，拼音正确含儿化 r）：
   派生条目单独写入 app/src/main/assets/cedict.tsv，与 Apache-2.0 代码隔离，
   署名与许可见 docs/DATA_SOURCES.md。
   - 已有词但拼音对不上：补正确拼音条目，词频沿用原词最高词频；
   - 缺失词（2-6 字、常用字集 GB2312 内）：补词条，词频按字数给低值，
     只补覆盖、不抢常用词排名。
2. mozillazg/phrase-pinyin-data（MIT）：CC-CEDICT 未覆盖的已有词拼音补正，
   写入 lexicon.tsv。
3. mozillazg/pinyin-data（MIT）：已有单字缺失的读音补入 lexicon.tsv。
4. 手工整理常用/网络/口语/儿化词（本项目，Apache-2.0）：写入 boost.tsv。

用法：
  python3 tools/build_lexicon_data.py \
      --cedict cedict.txt --phrase phrase_pinyin.txt --char char_pinyin.txt
数据源下载地址见 docs/DATA_SOURCES.md。脚本幂等：重复运行结果一致。
"""
import argparse
import re
import unicodedata
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"


def strip_tone(s: str) -> str:
    for a in "ǖǘǚǜüÜ":
        s = s.replace(a, "v")
    s = "".join(
        c for c in unicodedata.normalize("NFD", s)
        if unicodedata.category(c) != "Mn"
    )
    return s.lower()


def read_tsv(path: Path):
    out = []
    if not path.exists():
        return out
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) == 3 and parts[2].isdigit():
            out.append((parts[0], parts[1], int(parts[2])))
    return out


def write_tsv(path: Path, entries):
    # 按拼音、词频降序、词排序，保证可复现
    entries = sorted(set(entries), key=lambda e: (e[0], -e[2], e[1]))
    path.write_text(
        "".join(f"{p}\t{w}\t{f}\n" for p, w, f in entries), encoding="utf-8"
    )
    return len(entries)


def gb2312_chars():
    chars = set()
    for i in range(0x4E00, 0xA000):
        c = chr(i)
        try:
            c.encode("gb2312")
            chars.add(c)
        except UnicodeEncodeError:
            pass
    return chars


# 手工整理：日常/网络/口语/儿化/语气/地名/专业词（本项目，Apache-2.0）
CURATED = [
    ("saoma", "扫码", 20000), ("erweima", "二维码", 30000),
    ("dianzan", "点赞", 20000), ("wanghong", "网红", 20000),
    ("moyu", "摸鱼", 15000), ("bailan", "摆烂", 15000),
    ("dagongren", "打工人", 20000), ("tiaoxiu", "调休", 15000),
    ("chongdianbao", "充电宝", 20000), ("shoujike", "手机壳", 15000),
    ("xianshang", "线上", 20000), ("daihuo", "带货", 15000),
    ("bozhu", "博主", 15000), ("shechu", "社畜", 10000),
    ("jiankangma", "健康码", 15000), ("xingchengma", "行程码", 10000),
    ("doushi", "都是", 60000), ("huanqian", "还钱", 20000),
    ("zaban", "咋办", 20000), ("shashihou", "啥时候", 20000),
    ("shadongsxi", "啥东西", 10000), ("shadongxi", "啥东西", 20000),
    ("shawanr", "啥玩意儿", 8000), ("shawanyir", "啥玩意儿", 8000),
    ("zher", "这儿", 30000), ("nar", "那儿", 30000), ("nar", "哪儿", 30000),
    ("huar", "花儿", 10000), ("yidianr", "一点儿", 30000),
    ("wanr", "玩儿", 20000), ("meishir", "没事儿", 20000),
    ("yihuir", "一会儿", 30000), ("yikuair", "一块儿", 20000),
    ("zheyangr", "这样儿", 8000), ("nayangr", "那样儿", 8000),
    ("en", "嗯", 30000), ("ng", "嗯", 20000), ("o", "哦", 30000),
    ("ao", "噢", 15000), ("ei", "诶", 15000), ("ai", "哎", 20000),
    ("heng", "哼", 15000), ("hng", "哼", 8000), ("ma", "嘛", 20000),
    ("la", "啦", 30000), ("lo", "咯", 10000), ("yo", "哟", 15000),
    ("bei", "呗", 15000), ("luo", "啰", 8000), ("ne", "呢", 60000),
    ("ba", "吧", 60000), ("ya", "呀", 40000), ("wa", "哇", 20000),
    ("chongqing", "重庆", 60000), ("chengdu", "成都", 60000),
    ("xiamen", "厦门", 40000), ("changsha", "长沙", 40000),
    ("changchun", "长春", 40000), ("changcheng", "长城", 40000),
    ("liaojie", "了解", 60000), ("yinyue", "音乐", 50000),
    ("shuijiao", "睡觉", 50000), ("chongxin", "重新", 50000),
    ("chongfu", "重复", 40000), ("dushi", "都市", 40000),
    ("shoudu", "首都", 40000), ("hangzhang", "行长", 20000),
    ("renshen", "人参", 20000), ("cenci", "参差", 10000),
    ("juese", "角色", 40000), ("zhangda", "长大", 40000),
    ("xiaozhang", "校长", 40000), ("zengzhang", "增长", 30000),
    ("yinhang", "银行", 60000), ("pianyi", "便宜", 50000),
    ("bianyi", "便宜", 10000), ("haiyou", "还有", 80000),
    ("haiyao", "还要", 60000), ("haishi", "还是", 80000),
    ("haizi", "孩子", 60000), ("haizimen", "孩子们", 20000),
    ("shuaishipin", "刷视频", 15000), ("shuashipin", "刷视频", 15000),
    ("neijuan", "内卷", 20000), ("tangping", "躺平", 20000),
    ("jiajia", "加价", 8000), ("zhaijia", "宅家", 10000),
    ("yunketang", "云课堂", 8000), ("wangke", "网课", 20000),
    ("xianxia", "线下", 20000), ("zhuanfa", "转发", 30000),
    ("shoucang", "收藏", 30000), ("guanzhu", "关注", 40000),
    ("fensi", "粉丝", 30000), ("zhibo", "直播", 30000),
    ("waimai", "外卖", 40000), ("kuaidi", "快递", 40000),
    ("erji", "耳机", 30000), ("shouji", "手机", 60000),
    ("diannao", "电脑", 50000), ("ruanjian", "软件", 40000),
    ("yingjian", "硬件", 20000), ("chengxuyuan", "程序员", 30000),
    ("kaifa", "开发", 40000), ("ceshi", "测试", 40000),
    ("shangxian", "上线", 20000), ("xiaban", "下班", 40000),
    ("shangban", "上班", 50000), ("kaihui", "开会", 50000),
    ("shenqingxin", "申请信", 30000), ("shenqing", "申请", 60000),
    ("shenqingshu", "申请书", 30000), ("shenqingbiao", "申请表", 30000),
    ("shenqingren", "申请人", 20000), ("shenqingdan", "申请单", 15000),
    # 多音常用字：每个常用读音都要排得进候选前列（行/长/乐/重/还/得/着/了/为/发/干）
    ("xing", "行", 120000), ("hang", "行", 80000),
    ("chang", "长", 120000), ("zhang", "长", 100000),
    ("le", "乐", 100000), ("yue", "乐", 80000),
    ("zhong", "重", 120000), ("chong", "重", 80000),
    ("hai", "还", 150000), ("huan", "还", 80000),
    ("de", "得", 150000), ("dei", "得", 60000),
    ("zhe", "着", 120000), ("zhao", "着", 60000), ("zhuo", "着", 40000),
    ("le", "了", 180000), ("liao", "了", 60000),
    ("wei", "为", 120000), ("fa", "发", 100000),
    ("gan", "干", 100000), ("kan", "看", 120000),
    ("jue", "觉", 80000), ("jiao", "觉", 80000),
    ("du", "都", 150000), ("dou", "都", 120000),
    ("shao", "少", 100000), ("shao", "稍", 40000),
    ("bian", "便", 80000), ("pian", "便", 60000),
    ("cang", "藏", 60000), ("zang", "藏", 60000),
    ("chao", "朝", 80000), ("zhao", "朝", 80000),
    ("cheng", "盛", 60000), ("sheng", "盛", 80000),
    ("chong", "冲", 80000), ("diao", "调", 80000), ("tiao", "调", 80000),
    ("e", "恶", 60000), ("wu", "恶", 40000),
    ("fo", "佛", 60000), ("fu", "佛", 40000),
    ("gei", "给", 100000), ("ji", "给", 60000),
    ("ha", "哈", 80000), ("he", "和", 150000), ("huo", "和", 40000),
    ("jia", "假", 80000), ("jia", "价", 80000),
    ("jiang", "将", 100000), ("qiang", "强", 100000), ("jiang", "强", 40000),
    ("jiao", "教", 100000), ("jiao", "角", 80000), ("jue", "角", 60000),
    ("jie", "解", 80000), ("xie", "解", 40000),
    ("jin", "尽", 80000), ("jin", "仅", 80000),
    ("kong", "空", 80000), ("kong", "孔", 60000),
    ("liang", "量", 80000), ("liang", "凉", 60000),
    ("lu", "陆", 60000), ("liu", "陆", 40000),
    ("ma", "吗", 100000), ("ma", "妈", 80000),
    ("mai", "卖", 80000), ("mo", "没", 60000), ("mei", "没", 120000),
    ("nan", "难", 80000), ("nan", "南", 80000),
    ("ning", "宁", 60000), ("ning", "凝", 40000),
    ("pao", "跑", 80000), ("pao", "炮", 60000),
    ("qie", "切", 60000), ("qie", "且", 80000),
    ("san", "散", 60000), ("san", "三", 100000),
    ("sao", "扫", 60000), ("se", "色", 80000), ("shai", "色", 40000),
    ("she", "舍", 60000), ("shen", "什", 80000), ("shi", "什", 60000),
    ("shu", "数", 80000), ("shuo", "数", 40000),
    ("shuai", "率", 60000), ("lv", "率", 80000),
    ("ta", "他", 150000), ("ta", "她", 120000),
    ("tang", "汤", 60000), ("tiao", "条", 80000),
    ("wan", "万", 80000), ("wei", "尾", 60000),
    ("xiang", "相", 100000), ("xiang", "想", 100000),
    ("xiao", "校", 80000), ("xiao", "笑", 80000),
    ("xin", "信", 100000), ("xing", "姓", 80000), ("xing", "性", 100000),
    ("xiu", "宿", 40000), ("su", "宿", 60000),
    ("xue", "血", 80000), ("xie", "血", 60000),
    ("yan", "咽", 40000), ("ye", "咽", 40000),
    ("yao", "要", 150000), ("yao", "药", 80000),
    ("ying", "应", 100000), ("ying", "英", 80000),
    ("zai", "载", 60000), ("zai", "在", 180000),
    ("zang", "脏", 60000), ("zang", "藏", 60000),
    ("zha", "扎", 60000), ("zha", "查", 80000), ("cha", "查", 80000),
    ("zhan", "占", 80000), ("zhan", "战", 80000),
    ("zhao", "召", 60000), ("zhe", "折", 60000), ("she", "折", 40000),
    ("zheng", "正", 100000), ("zheng", "证", 80000),
    ("zhi", "只", 120000), ("zhi", "知", 100000),
    ("zhong", "种", 80000), ("zhong", "中", 180000),
    ("zhou", "周", 80000), ("zhu", "著", 60000), ("zhuo", "著", 40000),
    ("zhuan", "转", 80000), ("zhuan", "传", 80000), ("chuan", "传", 80000),
    ("zuo", "作", 100000), ("zuo", "做", 100000),

]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cedict", required=True)
    ap.add_argument("--phrase", required=True)
    ap.add_argument("--char", required=True)
    args = ap.parse_args()

    lexicon = read_tsv(ASSETS / "lexicon.tsv")
    boost = read_tsv(ASSETS / "boost.tsv")
    # 幂等：去掉上次手工补入的 curated，避免重复叠加（按词+拼音去重即可）
    by_word = defaultdict(list)
    for p, w, f in lexicon:
        by_word[w].append((p, f))
    max_freq = {w: max(f for _, f in v) for w, v in by_word.items()}
    have = {(p, w) for p, w, _ in lexicon}
    gb = gb2312_chars()

    # ---- CC-CEDICT ----
    cedict = {}
    pat = re.compile(r"^(\S+) (\S+) \[([^\]]+)\]")
    for line in Path(args.cedict).read_text(encoding="utf-8").splitlines():
        if line.startswith("#"):
            continue
        m = pat.match(line)
        if not m:
            continue
        simp, py = m.group(2), m.group(3)
        if not all("一" <= c <= "鿿" for c in simp):
            continue
        p = "".join(
            (x[:-1] if x[-1].isdigit() else x).replace("u:", "v").lower()
            for x in py.split()
        )
        if not p.isalpha():
            continue
        cedict.setdefault(simp, set()).add(p)

    cedict_entries = []
    corrected = added = 0
    freq_by_len = {1: 500, 2: 150, 3: 90, 4: 60, 5: 40, 6: 35}
    for word, pinyins in cedict.items():
        if word in by_word:
            existing = {p for p, _ in by_word[word]}
            for p in pinyins - existing:
                cedict_entries.append((p, word, max_freq[word]))
                corrected += 1
        elif 1 <= len(word) <= 6 and all(c in gb for c in word):
            for p in pinyins:
                cedict_entries.append((p, word, freq_by_len[len(word)]))
                added += 1
    n_cedict = write_tsv(ASSETS / "cedict.tsv", cedict_entries)

    # ---- phrase-pinyin-data 补正（CC-CEDICT 未覆盖的）----
    phrase = {}
    for line in Path(args.phrase).read_text(encoding="utf-8").splitlines():
        if line.startswith("#") or ":" not in line:
            continue
        w, py = line.split(":", 1)
        phrase[w.strip()] = "".join(strip_tone(x) for x in py.strip().split())
    lex_add = []
    phrase_fixed = 0
    cedict_have = {(p, w) for p, w, _ in cedict_entries}
    for word, p in phrase.items():
        if word in by_word and (p, word) not in have and (p, word) not in cedict_have:
            lex_add.append((p, word, max_freq[word]))
            phrase_fixed += 1

    # ---- pinyin-data 单字缺失读音 ----
    char_fixed = 0
    for line in Path(args.char).read_text(encoding="utf-8").splitlines():
        m = re.match(r"U\+[0-9A-F]+: ([^#]+)# (.)", line)
        if not m:
            continue
        ch = m.group(2)
        if ch not in by_word or len(ch) != 1:
            continue
        for raw in m.group(1).strip().split(","):
            p = strip_tone(raw)
            if p.isalpha() and (p, ch) not in have:
                lex_add.append((p, ch, 80))
                have.add((p, ch))
                char_fixed += 1

    # 候选读音错配清理：词在 CC-CEDICT 里且词库拼音不在其读音集合内，
    # 说明是首选读音拼错的（如重庆 zhongqing），删掉错配条目；
    # CC-CEDICT 列出的多读音（如便宜 pianyi/bianyi）都保留。
    kept = []
    dropped = 0
    for p_, w_, f_ in lexicon:
        if len(w_) >= 2 and w_ in cedict and p_ not in cedict[w_]:
            dropped += 1
            continue
        kept.append((p_, w_, f_))
    n_lex = write_tsv(ASSETS / "lexicon.tsv", kept + lex_add)
    print(f"读音错配条目删除: {dropped}")

    # ---- 手工常用词进 boost（去重、去掉无效条目）----
    boost_map = {(p, w): f for p, w, f in boost}
    for p, w, f in CURATED:
        if " " in p or f <= 1:
            continue
        boost_map[(p, w)] = max(boost_map.get((p, w), 0), f)
    n_boost = write_tsv(
        ASSETS / "boost.tsv", [(p, w, f) for (p, w), f in boost_map.items()]
    )

    print(f"cedict.tsv: {n_cedict} 条（拼音补正 {corrected}，新增词 {added}）")
    print(f"lexicon.tsv: {n_lex} 条（phrase 补正 {phrase_fixed}，单字读音补 {char_fixed}）")
    print(f"boost.tsv: {n_boost} 条")


if __name__ == "__main__":
    main()
