# 数据来源与许可

舒写代码以 Apache-2.0 开源。内置离线数据来自以下开源项目，逐项标注来源与许可；
数据文件与代码分开，遵循各自许可。

| 数据 | 用途 | 来源 | 许可 |
|------|------|------|------|
| `app/src/main/assets/lexicon.tsv` | 拼音词库（拼音/词/词频） | 由 [jieba](https://github.com/fxsjy/jieba) 词频表与 [mozillazg/pinyin-data](https://github.com/mozillazg/pinyin-data) 汉字读音离线生成，0.1.1.4 起经 [mozillazg/phrase-pinyin-data](https://github.com/mozillazg/phrase-pinyin-data) 补正多音字词拼音 | MIT |
| `app/src/main/assets/cedict.tsv` | 拼音补正与扩充词条（拼音/词/词频） | 派生自 [CC-CEDICT](https://www.mdbg.net/chinese/dictionary?page=cc-cedict)（MDBG 发布，125714 条，社区维护的汉英词典，拼音含儿化） | CC BY-SA 4.0（本文件为派生数据，遵循相同方式共享；署名：CC-CEDICT / MDBG 与贡献者） |
| `app/src/main/assets/syllables.txt` | 合法拼音音节表 | 同上 pinyin-data 读音去重 | MIT |
| `app/src/main/assets/boost.tsv` | 人名/口语/专业词/多音常用字加权 | 本项目手工整理 | Apache-2.0 |
| `app/src/main/assets/boost.tsv`（末尾三条） | 爬虫词库种子词条：桂枝汤/长恨歌/阿胶（正确读音加权） | 爬虫脚本 lexicon_suite.py 的种子条目（polyphone_overrides.json），经 `tools/import_crawler_lexicon.py` 转换；完整爬虫产出（jin_lexicon.simp.dict.yaml / merged_lexicon.csv / lexicon_state.json）用同一脚本批量导入，不引入 rime-ice 词表 | 本项目手工整理，Apache-2.0（种子词条本身）|
| `app/src/main/assets/boost.tsv`（0.1.2.8 追加 402 条） | 中文维基 50 篇真跑抓取后严格过滤的新词（词/读音/语料相对权重） | 本项目爬虫管线 `tools/crawler/`（lexicon_suite 抓取 + jieba 分词/新词发现 + `filter_crawl_output.py` 后过滤 + `tools/import_crawler_lexicon.py` 转换）；种子见 `tools/crawler/seeds_zh_wiki.txt`，规则与逐项丢弃数见该目录 README。维基正文 CC BY-SA 4.0，词表为派生事实列表 | Apache-2.0（本项目整理部分；来源说明见 `tools/crawler/README.md`） |
| `app/src/main/assets/words-en.tsv`、`words-de.tsv` | 英文/德文联想词表（前 8000） | [FrequencyWords](https://github.com/hermitdave/FrequencyWords) 2018 词频 | CC BY-SA 4.0（数据文件本身遵循该许可，署名见此表） |
| `app/src/main/assets/s2t.txt` | 简体→繁体字级映射 | [OpenCC](https://github.com/BYVoid/OpenCC) STCharacters | Apache-2.0 |
| 表情数据（代码内 `EmojiData.kt`） | 表情/颜文字 | Unicode 表情字符本身（系统字体渲染）+ 本项目整理分类 | Apache-2.0（字符本身无图片授权问题） |
| 日语转换词典（代码内） | 假名→汉字常用词 | 本项目手工整理 | Apache-2.0 |
| `app/src/main/font/shuxie-sans.otf.b64`（构建解码为 assets/shuxie-sans.otf） | 内置无衬线字体子集（界面/键帽/候选，绕开主题手写字体对 sans-serif 的映射） | [Noto Sans CJK SC](https://github.com/notofonts/noto-cjk) Regular 子集（拉丁/德文/假名/谚文字母/界面字/词库常用词汉字） | SIL OFL 1.1（全文见 `docs/fonts/OFL-1.1.txt`；字体单独遵循 OFL，不随代码 Apache-2.0） |
| `app/src/main/assets/unihan.tsv` | 单字读音补充（生僻字按拼音可打，词频 1 排序靠后） | [Unicode Unihan 数据库](https://www.unicode.org/charts/unihan.html) Unihan_Readings.txt（Unicode 15.1）kMandarin + kHanyuPinyin 并集，经 `tools/build_unihan_data.py` 生成；单字覆盖 20925 → 41444 | Unicode 许可（Unicode License Agreement；数据 © Unicode, Inc.） |

## 为什么不接《新华字典 / 新华大词典 / 现代汉语词典》

《新华字典》《现代汉语词典》等为商务印书馆等出版机构的版权作品
（《新华字典》由商务印书馆出版经营，品牌与内容均受版权/商标保护，
曾有相关诉讼判决），没有开源授权。未经授权抓取或内置其内容进
Apache-2.0 开源仓库属于侵权，因此不接入。

合法替代评估（0.1.1.4）：

- **CC-CEDICT**（CC BY-SA 4.0，125714 条，带正确拼音含多音字与儿化）：
  已接入，派生条目单独放 `cedict.tsv` 隔离许可、署名见上表。
- **mozillazg/phrase-pinyin-data / pinyin-data**（MIT）：已接入补正。
- **jieba**（MIT，Copyright (c) 2013 Sun Junyi）：原词库词频来源，继续使用。0.1.2.8 另评估其 dict.txt 全量（349046 条）与现有词库重叠：已有 109691、缺口 227540；按「全字唯一读音 / 短语词典逐字核对」可可靠给拼音的分别为 80388 / 14770 条，但词频 ≥10 的安全子集仅约 4663 条且多为年代人名/机构全称/生僻长词，实用性未验证，本批未批量导入（见 tools/crawler/README.md）。
- **THUOCL 清华开放中文词库**（领域词表带文档频率、无拼音）：0.1.2.8 实测评估（11 文件共 156289 词，
  与现有词库并集已有约 19518、缺口 136971、全字唯一读音可给拼音 32390 条，抽样多为地名/人名/物种名长尾）。
  许可口径有歧义：GitHub 仓库 LICENSE 为 MIT（Copyright (c) 2018 THUNLP）、官网简介称可用于研究与商业，
  但官网个人信息页另有「商用请发邮件洽谈技术许可」一句；且无拼音、自行注音易引入多音字错误。
  本版只做本地评估计数、不捆入不导入，待许可口径确认后再议（见 tools/crawler/README.md）。
- **Rime 词库（如 luna_pinyin）**：多为 LGPL/GPL 系许可，与本仓库
  Apache-2.0 + 数据隔离策略不合，未接入。（例外：五笔 86 码表见下节，
  单独隔离为数据文件并署名。）
- **通用规范汉字表 / 现代汉语常用词表**：官方字表/词表本身的转录
  仓库多未附明确许可证，未直接接入；常用字覆盖已由现有词库满足
  （GB2312 6763 字全覆盖，见 `tools/audit_pinyin.py`）。

## 生成与审计

- `tools/build_lexicon_data.py`：词库补全生成脚本（CC-CEDICT 补正/扩充、
  phrase 补正、单字读音补、读音错配删除、手工常用词），幂等可复现。
  数据源下载：CC-CEDICT 见上表链接；phrase/char 数据见 mozillazg 仓库。
- `tools/audit_pinyin.py`：覆盖率审计（音节、GB2312 汉字、常用词抽样）。
- 英文/德文词表与 cedict.tsv 为 CC BY-SA 4.0 数据，与 Apache-2.0 代码
  分开存放；再分发这些数据文件时请保留署名并遵循相同方式共享。

## 0.1.2.3 新增输入方式数据

- **五笔码表 `wubi.tsv`**：源自 Rime 官方 `wubi86.dict.yaml`
  （https://github.com/rime/rime-wubi，LGPL-3.0），取权重前 9 万条转为
  「编码\t词」两列单独存放；再分发该数据文件时请遵循 LGPL 并保留署名。
- **笔画序 `strokes.tsv` 与手写模板 `handwriting.tsv`**：由 makemeahanzi
  （https://github.com/skishore/makemeahanzi）图形数据的中位线生成；图形数据
  源自 Arphic PL KaitiM GB / PL UKai 字体（https://ftp.gnu.org/non-gnu/chinese-fonts-truetype/），
  遵循 Arphic Public License。笔画序为按中位线几何自动分类的五类笔画
  （横竖撇捺折），个别笔画可能判错，由查询端频率加权模糊排序与通配位
  兜底（0.1.2.4 起）；手写模板只含词库频率最高的约 1500 个单字。

- **Rime 主词典 `rime/my_keyboard.dict.yaml`**：只给 Rime 用户的接线文件（import_tables 引 cn_dicts/8105、cn_dicts/base、jin_lexicon.simp），不含词条数据。cn_dicts 须自备自 rime-ice，属 GPL，**不捆进本仓库**；`rime/jin_lexicon.simp.dict.yaml` 自 0.1.2.8 起是爬虫真跑过滤后的导入集（402 键，文件头注明来源/过滤规则）；0.1.2.7 的手工种子三条已在 `boost.tsv` 中，不在此重复。格式仍为 lexicon_suite export_rime_dictionaries 的行格式。
