# 舒写

一款为自己打字更顺手而做的安卓中文拼音输入法：选词要准，语言切换要顺，核心输入离线可用。

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84) ![License](https://img.shields.io/badge/License-Apache--2.0-blue) ![Status](https://img.shields.io/badge/Status-WIP-F5A623)

> 当前状态：第一版 0.1.1.3 测试构建已完成（debug APK，未上架、未发 Release）。下文「第一版范围」中列出的功能已实现并通过单元测试与打包验证，尚未经真机验证；路线图功能仍为规划。

## 📑 目录

- [English Version](#english-version)
- [功能亮点](#-功能亮点)
- [第一版范围](#-第一版范围)
- [后续路线图](#-后续路线图)
- [下载与安装](#-下载与安装)
- [系统要求](#-系统要求)
- [使用方式](#-使用方式)
- [付费与广告](#-付费与广告)
- [隐私与权限](#-隐私与权限)
- [手势 / 快捷键](#-手势--快捷键)
- [技术栈](#-技术栈)
- [本地开发](#-本地开发)
- [项目结构](#-项目结构)
- [版本历史](#-版本历史)
- [安全问题报告](#-安全问题报告)
- [参与贡献](#-参与贡献)
- [反馈](#-反馈)

## ✨ 功能亮点

第一版已实现：

- **选词要准：** 人名、口语、专业词不能总排在后面或找不到；个人词库参与候选排序，学错的词可以删。
- **打字时直接切语言：** 中文与英文、德文、日文、韩文之间，不用跳出键盘就能切换，并按应用记住上次用的语言。
- **常用语、剪贴板、表情放一起：** 常用语与剪贴板并排，表情入口就在常用语旁边，找起来不用到处翻。
- **左边一个工具箱：** 下拉栏收起在键盘最左边，快捷翻译、键盘调节、单手、悬浮、皮肤等都收在里面，更多设置放在最后。
- **本地优先：** 核心输入、词库与学习记录在设备本地完成，离线可用；密码等敏感输入框不学习。

## 🎯 第一版范围

第一版只做一件事：**让作者本人能把搜狗换掉，日常打字不别扭。** 其余功能全部保留在路线图里，后续逐版补齐，不删减。

### 第一版包含

**输入与选词**

- 简体中文拼音全键、拼音九键、英文全键
- 整句候选、候选栏展开、长按候选词置顶/降权/删词
- 模糊音开关（zh/z、ch/c、sh/s、n/l、in/ing、en/eng）
- 简拼（首字母）输入、拼音容错纠正
- 个人词库：自动学习、错误学习词删除、词频衰减
- 人名、口语、专业词的词库与排序策略（第一版重点验收项）
- 导入搜狗个人词库与常用短语（文本格式导入）
- 组合态生命周期明确：失焦、切语言、切后台时草稿不丢字、不重复上屏
- 光标手势（空格键滑动）、数字行、长按输入符号、中文标点

**多语言切换（基础版）**

- 中文 / 英文 / 德文 / 日文 / 韩文在打字中直接切换
- 德文：QWERTZ 布局，长按输入 ä、ö、ü、ß，基础词表
- 日文：罗马字转假名，基础汉字转换
- 韩文：双字母（두벌식）组合输入，组字删除回退正确
- 按应用记住输入语言，可开关

**常用语、剪贴板与表情**

- 自定义常用语（缩写展开），与剪贴板历史并排展示
- 固定剪贴板、剪贴板敏感内容过滤与自动过期
- 表情入口在常用语旁边，含最近使用表情

**工具箱（第一版先上这些）**

- 键盘调节（高度、字体大小）、抬高模式、按键反馈（音效/振动）
- 单手键盘、夜间模式、繁体输入切换
- 个性皮肤（内置数套，可切换）、定制工具栏
- 帮助与反馈、更多设置（工具箱最后一项）

**隐私与基础质量**

- 核心输入完全离线，词库与学习记录只存本地
- 敏感输入框（密码等）不学习、不记录；无痕模式开关；一键清除学习记录
- 设置、词库、常用语的导出与导入备份
- 首次启用引导：跳转系统设置、切换教学、试打验证
- TalkBack 基础支持、全面屏手势防冲突

### 第一版验收线（建议值，待确认）

- 日常中文输入：常用句候选首选命中率明显优于当前搜狗体验（以作者一周实测为准）
- 按键反馈延迟肉眼无卡顿；键盘弹出不黑屏、不闪退
- 切换五种语言不丢已输入内容
- 断网状态下全部核心功能可用

### 第一版明确不做（进路线图）

双拼、笔画、五笔、手写（半屏/全屏）、滑行与上滑输入、快捷翻译、悬浮键盘、游戏键盘、机械键盘、语音输入、法语/西班牙语、繁体注音与粤语方案、语言包下载体系、RTL 语言、多设备同步。

## 🗺 后续路线图

功能清单中的全部条目都会做，按阶段推进：

- **第二阶段（补齐作者点名的键盘与工具）：** 双拼（小鹤/自然码等方案可选）、笔画、半屏手写、滑行输入、上滑输入、快捷翻译、悬浮键盘、游戏键盘、机械键盘、语音输入、自定义背景与按键布局。
- **第三阶段（补齐语言与方案）：** 五笔、全屏手写、繁体中文（注音、仓颉/速成、粤语拼音）、法语、西班牙语，及各语言的本地化验收（标点、大小写、复合词、变体隔离）。
- **第四阶段（体系化）：** 语言包下载/增量更新/校验回滚、RTL 与双向文本、折叠屏与平板布局、分离式键盘、外接键盘与物理键盘布局映射、自动填充联动、Direct Boot 降级、可选的加密同步。
- **贯穿始终：** 词库授权审计、伪本地化测试、按语言最低可用验收清单、引擎与语言包版本兼容矩阵、纯本地诊断包导出。

完整功能规划清单的模块摘要见仓库历史版本与后续补充的规划文档；清单条目不因分期而删除。

## 📲 下载与安装

暂无正式发布。0.1.1.3 为 debug 测试构建，验证稳定后将在本仓库 Releases 提供 APK；也可按下方本地开发说明自行构建。

## 📱 系统要求

| 平台 | 最低版本 | 备注 |
|------|------|------|
| Android | Android 15（API 35）起 | 第一版目标系统；以正式工程配置为准 |

## 🚀 使用方式

第一版发布后的预期流程：

1. 安装 APK，打开舒写。
2. 按引导跳转系统设置，启用舒写输入法并切换为当前输入法。
3. 在试打区验证拼音、候选与语言切换是否正常。
4. 导入原有词库与常用短语（如有），开始日常使用。

## 💰 付费与广告

- **价格：** 免费（规划）
- **内购项目：** 无（规划）
- **广告：** 无（规划）

## 🔒 隐私与权限

以下为设计要求，待开发后按实际代码与依赖逐项核实再更新：

- **申请的权限：** 核心输入规划为零敏感权限；语音输入等可选功能用到的权限在使用时再申请并说明用途。
- **数据处理：** 核心输入、词库与学习记录规划为纯本地处理；翻译、语言包下载等联网功能将单独标注数据流向。
- **数据收集：** 规划不接入统计与广告 SDK。
- **本地存储：** 个人词库、常用语、剪贴板历史与设置存于应用私有目录。
- **数据清除：** 应用内提供清除学习记录、剪贴板历史与全部本地数据的入口。
- **隐私政策：** 无独立隐私政策网页（发布前补充）。

**第三方服务与数据流向：** 尚未开发，无实际接入的第三方服务；接入时将在此表逐项列出。

## ⌨️ 手势 / 快捷键

| 触发方式 | 适用场景 | 功能 |
|---------|---------|------|
| 空格键左右滑动 | 输入中 | 移动光标 |
| 长按按键 | 全键键盘 | 输入数字、符号或变音字母 |
| 双击空格 | 句末 | 输入句号（可关闭） |

## 🛠 技术栈

原生 Android（Kotlin 2.0.21），InputMethodService，程序化 View 界面（无 Compose/AndroidX 依赖）。拼音引擎为自研 DP 切分 + 离线词库；词库数据来源与许可见 [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md)。构建：Gradle 8.9 + Android Gradle Plugin 8.7.3，compileSdk/targetSdk 35，minSdk 35。

## 💻 本地开发

环境要求：JDK 17、Android SDK 35（platform 与 build-tools）。

```bash
./gradlew assembleDebug        # 构建 debug APK
./gradlew testDebugUnitTest    # 运行单元测试
```

Gradle 守护进程无法通信的环境可用手动脚本：设置 `JAVA_HOME`、`ANDROID_HOME`、`KOTLINC_HOME` 后运行 `./tools/build-manual.sh`。

## 🗂 项目结构

```text
ShuxieInput-method./
├── app/src/main/java/com/zilo1002/shuxie/
│   ├── MainActivity.kt        # 启用引导、设置、导入导出
│   ├── engine/                # 拼音/假名/韩文/联想引擎（纯逻辑，可测）
│   ├── data/Store.kt          # 本地数据：设置、个人词库、常用语、剪贴板
│   └── ime/                   # InputMethodService 与皮肤
├── app/src/main/assets/       # 离线词库与词表（来源见 docs/DATA_SOURCES.md）
├── app/src/test/              # 单元测试
├── docs/DATA_SOURCES.md       # 数据来源与许可
├── tools/build-manual.sh      # 无 Gradle 守护进程时的手动构建脚本
├── README.md
└── LICENSE                    # Apache License 2.0
```

## 📜 版本历史

版本号规则：四位版本号（如 0.1.1.1），每一位逢 10 进 1（0.1.1.9 的下一版是 0.1.2.0）。

### [0.1.1.3] — 2027-01-01

- 新增：九键音节筛选列——组字时左列由标点竖排变成候选音节（如打 64 出现 ni/mi/n/m），点选锁定该段、候选只保留以它开头的词，当前音节高亮；无组字时恢复标点竖排
- 新增：分词键——九键组字时 1 键变「分词」、全键组字时左下键变「分词」，点按插入拼音隔断并真实影响切分与候选（如 xi'an 首选「西安」）
- 新增：键盘选择面板——工具栏 ⌨ 入口打开网格面板（拼音九键/拼音全键/英文全键/多语言键盘，当前项高亮）；半屏手写/全屏手写/笔画/五笔/双拼按路线图未实现，面板中明确标注「即将推出」，点按只提示不假装可用
- 新增：按键按下气泡放大（全键字母、九键字母串、数字键），跟随皮肤配色；候选栏首选整词/整句高亮胶囊、拼音切分小字、展开箭头
- 改进：中英互切记住上次中文键盘类型（九键切英文再切回仍是九键）；工具栏图标化（工具箱/常用语/表情/键盘选择/语言）
- 修复：九键几何布局平均对齐——5 列严格网格（列宽 0.9/1/1/1/1.1，中间三列等宽），行高一致、键间距横竖统一 5dp，跨行键（左列/回车）高度等于所跨行高加间距，底行与上方同列对齐；全键底行权重合计与其它行一致
- 说明：debug 测试构建，未经真机验证

### [0.1.1.2] — 2027-01-01

- 改进：中/英键点按只在中文与上次外语间一键互切（不再五种轮换），键面显示「中/EN」式去向；长按打开大号选择面板，中/英/德/日/韩与九键/全键一屏点选、当前项高亮；工具栏语言/九键全键改为醒目胶囊按钮；组合态中切换先上屏首选汉字，不丢字
- 修复：选词排序——整句连拼计分重做（每词固定罚分 + 多字词长度奖励），不再被高频单字拼凑压过；日常句子拼音模拟验收首选 20/20（0.1.1.1 为 2/20）；补常用词加权（便宜、号码、天气、中文等）
- 改进：按键按下高亮、字号层级与间距调整、默认皮肤「宣纸」配色微调；打字时不再每按一键重建整个键盘，词库加载减少重复计算
- 说明：debug 测试构建，未经真机验证

### [0.1.1.2] — 2027-01-01

- Improved: tapping the Chinese/foreign key now toggles in one tap between Chinese and the last-used foreign language (no more five-language cycling), with the destination shown on the key (e.g. 中/EN); long-press opens a large selection panel with Chinese/English/German/Japanese/Korean and 9-key/full-key on one screen, current choice highlighted; toolbar language and keyboard-type entries are now prominent pill buttons; switching mid-composition commits the top Chinese candidate first, so no text is lost
- Fixed: candidate ranking — sentence concatenation scoring redone (fixed per-word penalty plus multi-character word bonus) so high-frequency single-character soup no longer wins; top candidate on a 20-sentence everyday-pinyin simulation went from 2/20 to 20/20; common-word boosts added （便宜， 号码， 天气， 中文， etc.)
- Improved: key press highlighting, type-size hierarchy and spacing, default “宣纸” skin colors refined; typing no longer rebuilds the whole keyboard on every keystroke, and lexicon loading does less repeated work
- Note: debug test build, not yet verified on a real device

### [0.1.1.1] — 2027-01-01

- 修复：九键打字只出数字、不出汉字候选。九键候选改为精确词 + 前缀补全 + 连拼切分，打字中途（如 nihao 打到 644）也有候选；组字区显示首选候选拼音而非数字串
- 修复：点按九键数字键只进组合态，长按数字键才上屏数字本身；有组合无候选时空格不吞字
- 修复：编辑器声明 NO_SUGGESTIONS/敏感框时不再停中文候选（只停英文联想与学习）
- 说明：debug 测试构建，未经真机验证

### [0.1.1] — 2027-01-01

- 修复：九键键盘按搜狗式 5 列布局重排（补 1 @/. 键、重输键、0 空格宽键、中/英键、符与 123、左列标点竖排跨 3 行、回车跨 2 行，数字小字在字母上方）
- 修复：顶部工具栏改为紧凑单行不换行；候选栏与工具栏共用一行高度，空候选不再留白，键盘总高度恢复正常（全键同样生效）
- 说明：debug 测试构建，未经真机验证

### [0.1.0] — 2027-01-01

- 新增：第一版全部范围功能（拼音全键/九键、英文、德/日/韩基础切换、常用语与剪贴板、表情、工具箱、皮肤、模糊音、个人词库、搜狗文本导入、备份导出/导入、首次启用引导）
- 新增：离线词库（约 10.8 万条）与数据来源说明
- 说明：debug 测试构建，未经真机验证

## 🛡 安全问题报告

发现安全漏洞，请通过 [GitHub 私密漏洞报告](https://github.com/zilo1002/ShuxieInput-method./security/advisories/new) 私下联系。请勿公开提交漏洞细节。

## 🤝 参与贡献

欢迎提交 Issue 与 Pull Request。当前处于需求规划阶段，功能建议与词库来源建议尤其欢迎。

## 📬 反馈

问题与建议请通过 [Issues](https://github.com/zilo1002/ShuxieInput-method./issues) 联系。

---

© 2027 zilo1002. 本项目基于 Apache License 2.0 开源，详见 [LICENSE](LICENSE)。

---

## English Version

[中文版本](#-目录)

# Shuxie

An Android Chinese pinyin input method built first for its author's own typing: accurate candidates, in-typing language switching, and offline core input.

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84) ![License](https://img.shields.io/badge/License-Apache--2.0-blue) ![Status](https://img.shields.io/badge/Status-WIP-F5A623)

> Status: version 0.1.1.3 test build completed (debug APK, not released). Features in the Version 1 scope below are implemented and verified by unit tests and packaging; not yet verified on a real device. Roadmap items remain planned.

## Table of Contents

- [Features](#-features)
- [Version 1 Scope](#-version-1-scope)
- [Roadmap](#-roadmap)
- [Download & Installation](#-download--installation)
- [System Requirements](#-system-requirements)
- [How to Use](#-how-to-use)
- [Pricing & Ads](#-pricing--ads)
- [Privacy & Permissions](#-privacy--permissions)
- [Gestures / Shortcuts](#-gestures--shortcuts)
- [Tech Stack](#-tech-stack)
- [Local Development](#-local-development)
- [Project Structure](#-project-structure)
- [Version History](#-version-history)
- [Security](#-security)
- [Contributing](#-contributing)
- [Feedback](#-feedback)

## ✨ Features

Implemented in v1:

- **Accurate candidates:** names, colloquialisms, and professional terms should not be buried or missing; a personal lexicon feeds ranking, and wrongly learned words can be deleted.
- **In-typing language switching:** Chinese, English, German, Japanese, and Korean without leaving the keyboard, remembered per app.
- **Phrases, clipboard, and emoji together:** common phrases sit next to clipboard history, with the emoji entry beside them.
- **A toolbox on the left:** quick translation, keyboard adjustment, one-hand mode, floating keyboard, skins, and more, tucked into a dropdown; More Settings stays last.
- **Local-first:** core input, lexicon, and learning stay on device and work offline; sensitive fields are never learned.

## 🎯 Version 1 Scope

Version 1 has one goal: **the author can replace Sogou for daily typing without friction.** Everything else stays on the roadmap and will be built in later phases; nothing is dropped.

Included: Simplified Chinese pinyin full-key and 9-key, English full-key; sentence candidates, expandable candidate bar, long-press pin/demote/delete; fuzzy-pinyin toggles; initial-letter input and pinyin typo tolerance; personal lexicon with learning, deletion, and frequency decay; name/colloquial/professional lexicon strategy as a key acceptance item; importing Sogou lexicon and phrases from text; well-defined composing lifecycle; cursor gestures, number row, long-press symbols, Chinese punctuation. Basic in-typing switching among Chinese, English, German (QWERTZ, long-press ä/ö/ü/ß), Japanese (romaji to kana with basic kanji conversion), and Korean (Dubeolsik composition), remembered per app. Common phrases beside clipboard history with pinning, sensitive-content filtering, and auto-expiry; emoji entry beside phrases. Toolbox v1: keyboard adjustment (height, font size), raise mode, key feedback, one-hand keyboard, night mode, Traditional Chinese toggle, built-in skins, customizable toolbar, help & feedback, and More Settings last. Fully offline core input; no learning in sensitive fields; incognito toggle; one-tap clearing of learned data; export/import backup; first-run enablement guide; basic TalkBack support and gesture-conflict handling.

Explicitly later: shuangpin, stroke, Wubi, handwriting, swipe typing, quick translation, floating/game/mechanical keyboards, voice input, French/Spanish, Zhuyin/Cantonese schemes, downloadable language packs, RTL languages, and multi-device sync.

## 🗺 Roadmap

- **Phase 2:** shuangpin (Xiaohe, Ziranma, etc.), stroke input, half-screen handwriting, swipe and swipe-up input, quick translation, floating keyboard, game keyboard, mechanical keyboard, voice input, custom backgrounds and layouts.
- **Phase 3:** Wubi, full-screen handwriting, Traditional Chinese schemes (Zhuyin, Cangjie, Cantonese pinyin), French, Spanish, and per-language localization acceptance.
- **Phase 4:** downloadable language packs with incremental updates and rollback, RTL/BiDi, foldable and tablet layouts, split keyboard, external keyboard mapping, autofill integration, Direct Boot fallback, optional encrypted sync.
- **Throughout:** lexicon license auditing, pseudo-localization testing, per-language minimum acceptance checklists, engine/language-pack compatibility matrix, local diagnostics export.

## 📲 Download & Installation

No formal release yet. 0.1.1.3 is a debug test build; an APK will be published in Releases after on-device verification. You can also build it locally as described below.

## 📱 System Requirements

| Platform | Minimum version | Notes |
|------|------|------|
| Android | Android 15 (API 35) and later | Version 1 target; subject to the actual project configuration |

## 🚀 How to Use

Expected flow after v1 ships: install the APK, follow the guide to enable Shuxie in system settings and switch to it, verify typing in the test area, optionally import your existing lexicon and phrases, then type as usual.

## 💰 Pricing & Ads

- **Price:** Free (planned)
- **In-App Purchases:** None (planned)
- **Ads:** None (planned)

## 🔒 Privacy & Permissions

Design requirements, to be verified against actual code and dependencies once development starts:

- **Permissions requested:** zero sensitive permissions planned for core input; optional features request permissions only when used, with an explanation.
- **Data processing:** core input, lexicon, and learning planned as local-only; networked features such as translation or language-pack downloads will be documented separately.
- **Data collection:** no analytics or advertising SDKs planned.
- **Local storage:** personal lexicon, phrases, clipboard history, and settings in the app-private directory.
- **Data deletion:** in-app controls to clear learned data, clipboard history, and all local data.
- **Privacy policy:** no standalone privacy policy page yet; to be added before release.

**Third-Party Services & Data Flow:** none integrated yet; each service will be listed here when added.

## ⌨️ Gestures / Shortcuts

| Trigger | Applies to | Function |
|---------|---------|------|
| Swipe on space bar | While typing | Move cursor |
| Long-press a key | Full-key keyboard | Numbers, symbols, or accented letters |
| Double-tap space | End of sentence | Insert period (can be disabled) |

## 🛠 Tech Stack

Native Android (Kotlin 2.0.21), InputMethodService, programmatic Views (no Compose/AndroidX). Custom DP-segmentation pinyin engine with an offline lexicon; data sources and licenses in [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md). Build: Gradle 8.9 + Android Gradle Plugin 8.7.3, compileSdk/targetSdk 35, minSdk 35.

## 💻 Local Development

Requirements: JDK 17, Android SDK 35 (platform and build-tools).

```bash
./gradlew assembleDebug        # Build the debug APK
./gradlew testDebugUnitTest    # Run unit tests
```

Where the Gradle daemon cannot communicate, use the manual script: set `JAVA_HOME`, `ANDROID_HOME`, and `KOTLINC_HOME`, then run `./tools/build-manual.sh`.

## 🗂 Project Structure

```text
ShuxieInput-method./
├── app/src/main/java/com/zilo1002/shuxie/
│   ├── MainActivity.kt        # Enablement guide, settings, import/export
│   ├── engine/                # Pinyin/kana/Hangul/suggestion engines (pure, tested)
│   ├── data/Store.kt          # Local data: settings, lexicon, phrases, clipboard
│   └── ime/                   # InputMethodService and skins
├── app/src/main/assets/       # Offline lexicon and wordlists (see docs/DATA_SOURCES.md)
├── app/src/test/              # Unit tests
├── docs/DATA_SOURCES.md       # Data sources and licenses
├── tools/build-manual.sh      # Manual build without the Gradle daemon
├── README.md
└── LICENSE                    # Apache License 2.0
```

## 📜 Version History

Versioning: four-part version numbers (e.g. 0.1.1.1); each part carries at 10 (the version after 0.1.1.9 is 0.1.2.0).

### [0.1.1.3] — 2027-01-01

- Added: 9-key syllable filter column — while composing, the left column switches from vertical punctuation to candidate syllables (e.g. ni/mi/n/m after typing 64); tapping one locks that segment and filters candidates to words starting with it, with the current syllable highlighted; punctuation returns when not composing
- Added: segmentation key — the 1 key (9-key) and bottom-left key (full-key) become a segmentation key while composing; tapping inserts a pinyin break that really affects segmentation and candidates (e.g. xi'an ranks 西安 first)
- Added: keyboard selection panel — the toolbar ⌨ entry opens a grid panel (Pinyin 9-key / Pinyin full-key / English full-key / Multilingual, current choice highlighted); half/full-screen handwriting, stroke, Wubi and Shuangpin are not yet implemented per the roadmap and are explicitly marked "coming soon" in the panel — tapping only shows a notice
- Added: key press bubble magnification (full-key letters, 9-key letter groups, digit keys) following the skin colors; candidate bar highlights the top word/sentence as a pill, with segmented pinyin and an expand arrow
- Improved: Chinese/English toggling remembers the last Chinese keyboard type (9-key → English → back to 9-key); icon-based toolbar (toolbox / phrases / emoji / keyboard selection / language)
- Fixed: even 9-key geometry — strict 5-column grid (column weights 0.9/1/1/1/1.1, middle three columns equal), uniform row height and 5dp key gaps both ways, spanning keys (left column / enter) exactly as tall as the rows plus gaps they span, bottom row aligned to the columns above; full-key bottom row weights sum to the same total as other rows
- Note: debug test build, not yet verified on a real device

### [0.1.1.1] — 2027-01-01

- Fixed: 9-key typing produced digits instead of Chinese candidates. 9-key candidates now combine exact words, prefix completions, and segmented concatenation, so candidates appear mid-typing (e.g. at 644 while typing nihao); the composing area shows the top candidate's pinyin instead of the digit string
- Fixed: tapping a 9-key digit only enters composition; long-pressing a digit commits the digit itself; space no longer swallows an unmatched composition
- Fixed: NO_SUGGESTIONS / sensitive fields no longer suppress Chinese candidates (only English suggestions and learning)
- Note: debug test build, not yet verified on a real device

### [0.1.1] — 2027-01-01

- Fixed: 9-key keyboard rearranged into the Sogou-style 5-column layout (added 1 @/. key, retype key, wide 0 space key, Chinese/English key, symbol and 123 keys, vertical punctuation column spanning 3 rows, enter spanning 2 rows, small digits above letters)
- Fixed: compact single-line toolbar with no wrapping; candidate bar and toolbar now share one row height, so empty candidates leave no blank space and total keyboard height is back to normal (full-key keyboard included)
- Note: debug test build, not yet verified on a real device

### [0.1.0] — 2027-01-01

- Added: full Version 1 scope (pinyin full/9-key, English, basic German/Japanese/Korean switching, phrases & clipboard, emoji, toolbox, skins, fuzzy pinyin, personal lexicon, Sogou text import, backup export/import, first-run guide)
- Added: offline lexicon (~108k entries) with data-source documentation
- Note: debug test build, not yet verified on a real device

## 🛡 Security

To report a security vulnerability, please contact us privately via [GitHub private vulnerability reporting](https://github.com/zilo1002/ShuxieInput-method./security/advisories/new). Do not disclose vulnerability details publicly.

## 🤝 Contributing

Issues and Pull Requests are welcome. Feature and lexicon-source suggestions are especially welcome at this planning stage.

## 📬 Feedback

Please use [Issues](https://github.com/zilo1002/ShuxieInput-method./issues) for questions and suggestions.

---

© 2027 zilo1002. This project is open source under the Apache License 2.0. See [LICENSE](LICENSE) for details.
