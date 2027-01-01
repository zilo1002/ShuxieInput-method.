# 数据来源与许可

舒写代码以 Apache-2.0 开源。内置离线数据来自以下开源项目，逐项标注来源与许可；
数据文件与代码分开，遵循各自许可。

| 数据 | 用途 | 来源 | 许可 |
|------|------|------|------|
| `app/src/main/assets/lexicon.tsv` | 拼音词库（拼音/词/词频） | 由 [jieba](https://github.com/fxsjy/jieba) 词频表（MIT）与 [mozillazg/pinyin-data](https://github.com/mozillazg/pinyin-data) 汉字读音（MIT）离线生成 | MIT |
| `app/src/main/assets/syllables.txt` | 合法拼音音节表 | 同上 pinyin-data 读音去重 | MIT |
| `app/src/main/assets/boost.tsv` | 人名/口语/专业词加权 | 本项目手工整理 | Apache-2.0 |
| `app/src/main/assets/words-en.tsv`、`words-de.tsv` | 英文/德文联想词表（前 8000） | [FrequencyWords](https://github.com/hermitdave/FrequencyWords) 2018 词频 | CC BY-SA 4.0（数据文件本身遵循该许可，署名见此表） |
| `app/src/main/assets/s2t.txt` | 简体→繁体字级映射 | [OpenCC](https://github.com/BYVoid/OpenCC) STCharacters | Apache-2.0 |
| 日语转换词典（代码内） | 假名→汉字常用词 | 本项目手工整理 | Apache-2.0 |

说明：

- 词库生成方式：取 jieba 词频表中 2–5 字、词频不低于阈值的词，用 pinyin-data
  的首选读音拼出无声调拼音；单字保留多音字的主要读音。生成脚本不在仓库内，
  数据文件即为最终产物，更新时重新生成并在此表注明。
- 英文/德文词表为 CC BY-SA 4.0 数据，与 Apache-2.0 代码分开存放；
  再分发这两个数据文件时请保留署名并遵循相同方式共享。
