#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""舒写拼音覆盖率审计（0.1.1.4 起）。

查四件事并给出数字：
1. 音节覆盖：syllables.txt 全部合法音节是否都有单字候选；
2. 常用字覆盖：GB2312 汉字（6763 字，含现代汉语常用字）是否都有读音条目；
3. 常用词/多音字词/地名/网络词抽样：词与正确拼音是否都在词库里；
4. 词条总量与各数据文件条数。

用法：python3 tools/audit_pinyin.py
"""
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"

# 抽样：(正确拼音, 词) —— 多音字词、地名、日常、网络、口语、儿化、专业
SAMPLE = [
    ("chongqing", "重庆"), ("chengdu", "成都"), ("xiamen", "厦门"),
    ("changsha", "长沙"), ("changchun", "长春"), ("changcheng", "长城"),
    ("liaojie", "了解"), ("yinyue", "音乐"), ("shuijiao", "睡觉"),
    ("chongxin", "重新"), ("chongfu", "重复"), ("dushi", "都市"),
    ("shoudu", "首都"), ("hangzhang", "行长"), ("yinhang", "银行"),
    ("renshen", "人参"), ("cenci", "参差"), ("juese", "角色"),
    ("zhangda", "长大"), ("xiaozhang", "校长"), ("pianyi", "便宜"),
    ("fangbian", "方便"), ("ganjing", "干净"), ("toufa", "头发"),
    ("faxian", "发现"), ("juede", "觉得"), ("haiyou", "还有"),
    ("haishi", "还是"), ("doushi", "都是"), ("saoma", "扫码"),
    ("erweima", "二维码"), ("dianzan", "点赞"), ("wanghong", "网红"),
    ("moyu", "摸鱼"), ("bailan", "摆烂"), ("dagongren", "打工人"),
    ("tiaoxiu", "调休"), ("chongdianbao", "充电宝"), ("xianshang", "线上"),
    ("daihuo", "带货"), ("bozhu", "博主"), ("shechu", "社畜"),
    ("zaban", "咋办"), ("shashihou", "啥时候"), ("zher", "这儿"),
    ("nar", "那儿"), ("yidianr", "一点儿"), ("yihuir", "一会儿"),
    ("nvren", "女人"), ("nver", "女儿"), ("lvyou", "旅游"),
    ("lvse", "绿色"), ("nve", "虐"), ("lve", "略"),
    ("nihao", "你好"), ("zhongguo", "中国"), ("xiexie", "谢谢"),
    ("jintian", "今天"), ("haizi", "孩子"), ("pengyou", "朋友"),
    ("laoshi", "老师"), ("xuesheng", "学生"), ("gongsi", "公司"),
    ("dianhua", "电话"), ("weixin", "微信"), ("zhifubao", "支付宝"),
    ("shurufa", "输入法"), ("pinyin", "拼音"), ("jiujian", "九键"),
    ("quanjian", "全键"), ("cangxia", "仓匣"), ("shuxie", "舒写"),
    ("beijing", "北京"), ("shanghai", "上海"), ("guangzhou", "广州"),
    ("shenzhen", "深圳"), ("hangzhou", "杭州"), ("wuhan", "武汉"),
    ("xian", "西安"), ("nanjing", "南京"), ("tianjin", "天津"),
    ("haerbin", "哈尔滨"), ("wulumuqi", "乌鲁木齐"), ("huhehaote", "呼和浩特"),
    ("shijiazhuang", "石家庄"), ("zhengzhou", "郑州"), ("kunming", "昆明"),
    ("lanzhou", "兰州"), ("yinchuan", "银川"), ("shenyang", "沈阳"),
    ("waimai", "外卖"), ("kuaidi", "快递"), ("erji", "耳机"),
    ("zhibo", "直播"), ("pinglun", "评论"), ("zhuanfa", "转发"),
    ("shoucang", "收藏"), ("guanzhu", "关注"), ("fensi", "粉丝"),
    ("neijuan", "内卷"), ("tangping", "躺平"), ("jiaban", "加班"),
    ("hesuan", "核酸"), ("yimiao", "疫苗"), ("kouzhao", "口罩"),
    ("chengxuyuan", "程序员"), ("ruanjian", "软件"), ("ceshi", "测试"),
    ("shangban", "上班"), ("xiaban", "下班"), ("kaihui", "开会"),
]


def read_tsv(name):
    out = []
    path = ASSETS / name
    if not path.exists():
        return out
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) == 3:
            out.append((parts[0], parts[1], int(parts[2])))
    return out


def main():
    files = {n: read_tsv(n) for n in ("lexicon.tsv", "cedict.tsv", "boost.tsv")}
    entries = [e for v in files.values() for e in v]
    have = {(p, w) for p, w, _ in entries}
    single = defaultdict(set)
    for p, w, _ in entries:
        if len(w) == 1:
            single[p].add(w)
    chars = {w for _, w, _ in entries if len(w) == 1}

    syllables = [
        l.strip()
        for l in (ASSETS / "syllables.txt").read_text(encoding="utf-8").splitlines()
        if l.strip()
    ]
    missing_syl = [s for s in syllables if s not in single]

    gb = []
    for i in range(0x4E00, 0xA000):
        c = chr(i)
        try:
            c.encode("gb2312")
            gb.append(c)
        except UnicodeEncodeError:
            pass
    missing_gb = [c for c in gb if c not in chars]

    missing_sample = [(p, w) for p, w in SAMPLE if (p, w) not in have]

    for name, v in files.items():
        print(f"{name}: {len(v)} 条")
    print(f"词条总计（去重前）: {len(entries)}，唯一单字 {len(chars)}")
    print(f"音节覆盖: {len(syllables) - len(missing_syl)}/{len(syllables)}"
          f"（无单字音节: {missing_syl}）")
    print(f"GB2312 汉字覆盖: {len(gb) - len(missing_gb)}/{len(gb)}"
          f"（缺: {missing_gb[:20]}）")
    print(f"常用词抽样: {len(SAMPLE) - len(missing_sample)}/{len(SAMPLE)}"
          f"（缺: {missing_sample}）")


if __name__ == "__main__":
    main()
