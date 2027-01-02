# 爬虫词库管线（lexicon_suite）

来源为用户提供的爬虫.zip（生成代码 + 三个手工种子词，无爬取产出数据），
在本仓库真跑过两次：3 页样本、50 页中文维基放大批（2027-01-02，0.1.2.8）。

## 文件

- `lexicon_suite.py`：抓取/过滤/归一化/增量合并/Rime 导出。含一处实测修复：
  `ScriptConverter` 原来把配置名写死 `s2t.json`，在 opencc-python-reimplemented
  下会找 `s2t.json.json` 整包崩溃；现两写法都试、都失败则安全降级（与类注释一致）。
  自带测试来自原 zip 的 test_lexicon_suite.py / test_new_words.py，跑通 6 例。
- `new_words.py`：分词与新词发现。`run_pipeline` 的词条计数走这里的
  jieba 分词（HMM=False）+ PMI/左右熵新词发现（min_count=5、max_len=4、min_pmi=3.0、
  min_entropy=1.0、拒首尾功能字），不是 crawl_terms 的空格/标点粗切（其计数在
  run_pipeline 中被弃用，只借它落盘正文文本）。
- `polyphone_overrides.json`：多音手工读音（桂枝汤/长恨歌/阿胶）。
- `seeds_zh_wiki.txt`：本次 50 篇中文维基种子（原入口是 example.com 占位符，已换）。
- `requirements.txt`：httpx / beautifulsoup4 / pypinyin / jieba /
  opencc-python-reimplemented / pytest。装进隔离 venv，不要动系统 Python。
- `filter_crawl_output.py`：导入前严格后过滤（见下），counts 逐项可审计。
- `firewall.sh`（原 zip 内）：**已逐行审阅、未运行、未收录**。它需 sudo 建专用
  系统用户并改 iptables，属于单机 Linux 专用部署脚本，与本管线运行无关；
  不要为跑通而关防火墙或绕 robots。

## 内置合规约束（抓取层，不是摆设）

robots.txt 逐 host 加载并按 UA 匹配；每请求前 delay 1.2s；只 http/https；
主机名解析后必须全为公网地址（拒内网/元数据地址）；只跟种子路径前缀内链接；
逐跳验重定向；只收 200 且 text/html；单页 2MB 上限；15s 超时。

## 复跑口径（0.1.2.8 定版）

1. 用舒写现有词库（lexicon+cedict+unihan+boost 的词列）生成 known_words.txt，
   传给 run_pipeline 的 known_words_file——但注意这是简体词表，维基繁体变体会漏过，
   所以第 3 步后过滤是必需的，不是可选美化。
2. `run_pipeline(seeds, out_dir, state_file, known_words_file=..., max_pages=种子数)`
   产出 merged_lexicon.csv / lexicon_state.json / jin_lexicon.{simp,trad}.dict.yaml。
   本次 50 页原始 6896 条简体词条（含繁体转简重复）。
3. `filter_crawl_output.py --crawl-out <产出目录>`（须在导入之前跑，导入后同批词
   已在 boost 里、再跑 accepted 为 0，属幂等正常）：
   已有词丢 1435 / 长度 2–6 外丢 119 / 首尾功能字丢 369 / 原始命中 <5 丢 3690 /
   音节不合法丢 0 / 含多音字且 pypinyin 短语词典逐字核对不上丢 851；
   留 432 行（全字唯一读音 420 + 短语词典核对 12），去重 402 键。
4. `../import_crawler_lexicon.py <filtered yaml>` 转入 `assets/boost.tsv`
   （本次 +402 条新词，校验：音节数=字数、音节在 syllables.txt、去重）。

权重口径要直说：词频是本语料内的 log 归一化相对权重（10–10000），不是全网词频；
只对「现有词库没有的词」导入，故不会把已有常用词按单语料热度灌爆。

## 基础词库评估（jieba / THUOCL，本批未批量导入）

两者都无拼音字段，拼音只能来自可靠来源（单字唯一读音 / 短语词典逐字核对），
多音靠猜的词一律不灌。按此口径实测（与现有 lexicon+cedict+unihan+boost 比）：

- jieba dict.txt（349046 条，CJK 337231）：已有 109691、缺口 227540；
  全字唯一读音可给拼音 80388 条，短语词典可核对 14770 条；
  但词频 ≥10 的安全子集仅约 4663 条，且多为年代人名/机构全称/生僻复合词，
  实用性与排名未经验证。**本批不导入**，留作单独批次按用途阈值再定。
  许可：MIT（Copyright (c) 2013 Sun Junyi），分发须保留许可声明（见 docs/DATA_SOURCES.md）。
- THUOCL（11 个领域文件共 156289 词）：已有约 19518（并集口径）、缺口 136971；
  全字唯一读音可给拼音 32390 条，抽样多为地名/人名/物种名长尾词。
  许可：GitHub 仓库 LICENSE 为 MIT（Copyright (c) 2018 THUNLP）且官网简介称可用于
  研究与商业，但官网个人信息页另有「商用请洽谈技术许可」一句，口径有歧义；
  **本批只做本地评估计数、不捆入不导入**，待许可口径确认后再议。

## 结论边界

- 舒写本体仍是自定义 Kotlin 拼音引擎（Lexicon.load 合并 assets 四个 tsv），
  不基于 Rime；「手机端 librime」只是建议，本批不换引擎。
- 词库效果（候选是否真的更好找）须真机复测，不能用本地条数冒充。
