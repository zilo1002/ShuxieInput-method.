# 舒写

一款为自己打字更顺手而做的安卓中文拼音输入法：选词要准，语言切换要顺，核心输入离线可用。

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84) ![License](https://img.shields.io/badge/License-Apache--2.0-blue) ![Status](https://img.shields.io/badge/Status-WIP-F5A623)

> 当前状态：第一版 0.1.3.0 测试构建已完成（debug APK，未上架、未发 Release）。下文「第一版范围」中列出的功能已实现并通过单元测试与打包验证，尚未经真机验证；路线图功能仍为规划。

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
- 光标手势（空格键滑动）、长按字母键出数字、长按输入符号、中文标点；成对符号打左半边自动补右半边

**多语言切换（基础版）**

- 中文 / 英文 / 德文 / 日文 / 韩文在打字中直接切换
- 德文：QWERTZ 布局（第一行 qwertzuiop、第三行 y 开头），长按输入 ä、ö、ü、ß 等变音字母，第一行字母长按带 1–0 数字角标（z 是 6，y 不带数字），基础词表
- 日文：罗马字全键盘（与英文同骨架，含上档键与第一行数字长按角标），罗马字转假名，基础汉字转换；库里没有独立的日文九键，日文输入结果走罗马字→假名路径
- 韩文：双字母（두벌식）组合输入，组字删除回退正确
- 按应用记住输入语言，可开关

**常用语、剪贴板与表情**

- 自定义常用语（缩写展开），与剪贴板历史并排展示
- 固定剪贴板、剪贴板敏感内容过滤与自动过期
- 表情入口在常用语旁边，含最近使用表情

**工具箱（第一版先上这些）**

- 快捷翻译（工具箱内；ML Kit 端上翻译，形态为候选栏上方的细条：左侧语言对可点开「选择语言」在中英/中日/中韩互译之间切换（上次选择会记住），中间是源文框，主键盘照常打字，选词、标点、数字都先进源文框，源文一变整句重译、译文实时以组字形式显示在宿主输入框里；语言对内自动按源文脚本定向（中文→对方语言、对方语言→中文），切换语言对保留源文并立即重译；点「确认」译文定稿上屏并清空源文框可翻下一句，点「关闭」退出；翻译中源文框转圈、宿主停留上一版译文；首次用某语言对需联网下载模型，核心打字不联网）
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

双拼/笔画/五笔/手写（半屏/全屏）已于 0.1.2.3 实现（小鹤双拼、86 版五笔等，覆盖与限制见版本历史）；滑行与上滑输入、悬浮键盘、游戏键盘、机械键盘、语音输入、法语/西班牙语、繁体注音与粤语方案、语言包下载体系、RTL 语言、多设备同步。

## 🗺 后续路线图

功能清单中的全部条目都会做，按阶段推进：

- **第二阶段（补齐作者点名的键盘与工具）：** 双拼（小鹤/自然码等方案可选）、笔画、半屏手写、滑行输入、上滑输入、悬浮键盘、游戏键盘、机械键盘、语音输入、自定义背景与按键布局。
- **第三阶段（补齐语言与方案）：** 五笔、全屏手写、繁体中文（注音、仓颉/速成、粤语拼音）、法语、西班牙语，及各语言的本地化验收（标点、大小写、复合词、变体隔离）。
- **第四阶段（体系化）：** 语言包下载/增量更新/校验回滚、RTL 与双向文本、折叠屏与平板布局、分离式键盘、外接键盘与物理键盘布局映射、自动填充联动、Direct Boot 降级、可选的加密同步。
- **贯穿始终：** 词库授权审计、伪本地化测试、按语言最低可用验收清单、引擎与语言包版本兼容矩阵、纯本地诊断包导出。

完整功能规划清单的模块摘要见仓库历史版本与后续补充的规划文档；清单条目不因分期而删除。

## 📲 下载与安装

暂无正式发布。0.1.3.0 为 debug 测试构建，验证稳定后将在本仓库 Releases 提供 APK；也可按下方本地开发说明自行构建。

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

按实际代码核实（0.1.3.0）：

- **申请的权限：** `VIBRATE`（按键振动，普通权限）；`RECORD_AUDIO`（麦克风，只在用户长按空格或点工具栏 🎤 触发语音输入时检查/申请，拒绝时语音不可用、打字不受影响）；`INTERNET`（仅当用户在工具箱使用快捷翻译且该语言对的端上模型尚未下载时联网下载模型，下载完成后翻译离线可用；核心打字不联网）。
- **数据处理：** 核心输入、词库与学习记录纯本地处理、完全离线。语音输入走安卓系统 SpeechRecognizer 识别服务，优先离线（EXTRA_PREFER_OFFLINE）；是否真离线取决于设备上的识别服务，可能联网——语音不承诺全离线。
- **数据收集：** 未接入统计与广告 SDK。
- **本地存储：** 个人词库、常用语、剪贴板历史与设置存于应用私有目录。
- **数据清除：** 应用内提供清除学习记录、剪贴板历史与全部本地数据的入口。
- **隐私政策：** 无独立隐私政策网页（发布前补充）。

**第三方服务与数据流向：** 语音识别为设备系统服务（见上）；快捷翻译使用 Google ML Kit 端上翻译引擎，译文在本机生成、不把文字发送给第三方翻译服务，但每个语言对首次使用需联网从 Google 服务器下载语言模型（下载成功后离线可用；无 Google Play 服务或该语言对无端上模型时下载会失败，细条会明确报错并提示换语言对）。

## ⌨️ 手势 / 快捷键

| 触发方式 | 适用场景 | 功能 |
|---------|---------|------|
| 空格键左右滑动 | 输入中 | 移动光标 |
| 长按按键滑动 | 九键/全键 | 出现该键自己的候选条（九键 ABC/数字/abc、全键字母/角标/小写），滑到哪项松手选哪项；短按不变 |
| 双击空格 | 句末 | 输入句号（可关闭） |

## 🛠 技术栈

原生 Android（Kotlin 2.0.21），InputMethodService，程序化 View 界面（无 Compose；AndroidX 仅为 ML Kit 传递依赖开启）。拼音引擎为自研 DP 切分 + 离线词库；词库数据来源与许可见 [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md)。构建：Gradle 8.9 + Android Gradle Plugin 8.7.3，compileSdk/targetSdk 35，minSdk 35。

## 💻 本地开发

环境要求：JDK 17、Android SDK 35（platform 与 build-tools）。

```bash
./gradlew assembleDebug        # 构建 debug APK
./gradlew testDebugUnitTest    # 运行单元测试
```

Gradle 守护进程无法通信的环境可用手动脚本：设置 `JAVA_HOME`、`ANDROID_HOME`、`KOTLINC_HOME` 后运行 `./tools/build-manual.sh`。

每版交付前必须跑候选审计门禁（设置 `JAVA_HOME`、`KOTLINC_HOME` 后运行 `./tools/audit_candidates.sh`），审计不过不许打包。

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

版本号规则：四位版本号（如 0.1.1.1），每一位逢 10 进 1（0.1.2.9 的下一版是 0.1.3.0）。

### [0.1.3.8] — 2027-01-02

- 切应用自动关闭键盘真修（纠正 0.1.3.7 的口径错误）：真机原话是「我现在切换应用，并没有自动关闭输入法键盘」——上一版把「切换屏幕时自动关闭输入法」误读成旋屏要收键盘，方向反了。本版先撤销旋屏收键盘：屏幕方向变化只按新方向真实尺寸重建布局适配，键盘保持打开、组字草稿/当前页不丢。切到别的 App 自动收键盘改走输入结束的四个生命周期信号统一排队（onFinishInputView / onFinishInput / onUnbindInput / onWindowHidden 先到者排同一 450ms 判定凭据，重复信号只重排不叠加）：旧写法只挂 onFinishInput、且把排队放在组字提交之后，任一收尾环节异常或宿主不给该回调收键盘就永远排不上。延时内有新输入框开始（同 App 内换框）仍撤任务不误关；切回文本框后系统照常打开。旋屏适配与切 App 自动关是两条独立路径。
- 清空即关联想补齐（真机复测「我点清空那个清空键，它也没有把联想词关掉」）：根因是联想只在组字为空时显示，而长按清空旧路径只在有组字时才清联想状态——正处在「无组字、联想在屏上」时点清空整段跳过；单击退格清了字段却不重绘候选栏，屏上旧联想词纹丝不动；九键/笔画「重输」键与手写键盘「清空」键从不碰联想。本版每条清空入口（单击退格、长按清空含无组字时、九键/笔画重输、手写清空）都把联想状态清掉并立刻重绘候选栏；一开始打新组字就清掉上一轮联想（不再删空后复活）；新输入会话开始重绘候选栏，不把上一会话的联想/候选带进来；数字串作前缀绝不生成联想内容。联想开着时选词上屏仍照常生成下一批联想。
- 符号分类点哪停哪（录屏逐帧复核，三次点靠后分类三次复现）：点靠后分类后页签条在下一帧直接跳回最前面、前面的分类（常用/中文/英文…）刷回来、刚点的分类被顶出屏外，帧间没有平滑滚动中间位——不是「滚到选中项」动画。代码对应两条：0.1.3.7 已删的显式「选中签左沿滚到视口最左」只是一条，漏掉的是点击处理仍整页 rebuildKeyboard()、新页签条 HorizontalScrollView 滚动位置默认归零。本版点分类只就地刷新页签高亮与下方符号网格内容，页签条本体不重建、横滑位置一点不变，前面的分类不顶开、不闪；进符号页/旋屏整页重建时按记录的横滑位置恢复原位；表情分类页签条同类问题（重建回最前）一并按记录+恢复堵漏；数字页切入符号栏同一口径。分类顺序与符号内容不变。
- 说明：本地测试构建，未经真机验证（切换应用/回桌面键盘是否可靠关闭、切回后打开是否干净、同 App 换框不误关、旋屏后键盘保持打开且布局适配、联想开时每个清空入口是否立刻关掉且不复活、再打字联想是否照常生成、点靠后符号分类页签条是否纹丝不动均待真机复测）。

### [0.1.3.8] — 2027-01-02

- App-switch auto-close fixed for real (correcting the 0.1.3.7 misreading): the device wording is "I switch apps now and the keyboard does not auto-close" — the previous release misread "close the keyboard when the screen switches" as rotation-should-hide, the opposite direction. Rotation hiding is withdrawn: an orientation change now only rebuilds the layout at the new real dimensions and the keyboard stays open (draft and current page intact). Auto-close on switching apps now queues one shared 450ms decision from all four input-end lifecycle signals (onFinishInputView / onFinishInput / onUnbindInput / onWindowHidden, whichever arrives first; repeats just re-queue the same token): the old path hung only on onFinishInput and queued after the composing commit, so any teardown failure or a host that never calls back meant the close was never queued. A new input session within the delay (switching fields in the same app) still cancels it; switching back to a text field reopens normally. Rotation adaptation and app-switch closing are separate paths.
- Clear now really turns association off (device retest "tapping the clear key doesn't turn the association words off either"): association only shows when composition is empty, and the old long-press-clear path only cleared association state when a composition existed — with no composition and associations on screen it skipped everything; single-tap delete cleared the field without repainting the candidate bar, so stale chips stayed visible; the nine-key/stroke "retype" keys and the handwriting clear key never touched association at all. Every clear entry (single-tap delete, long-press clear including the empty-composition case, nine-key/stroke retype, handwriting clear) now clears the association state and repaints the candidate bar immediately; starting a new composition clears the previous round (no resurrection when composition is deleted back to empty); a new input session repaints the bar so no previous-session chips carry over; a numeric prefix never generates association content. With association on, committing a word still generates the next round as before.
- Symbol categories stay where tapped (frame-by-frame frame-check of the screen recording; tapping a late category reproduced it three times): after tapping a late category the tab strip jumps straight back to the front in the next frame, the front categories (常用/中文/英文…) flash back in and the tapped category is thrown off-screen, with no smooth-scroll intermediate frames — it was not a scroll-to-selected animation. Two code paths matched: 0.1.3.7 removed the explicit "scroll selected tab's left edge to the viewport start" line, but the tap handler still rebuilt the whole keyboard, and the fresh tab strip's HorizontalScrollView starts at scroll 0. Now tapping a category only refreshes the tab highlights and the symbol grid below in place: the strip itself is never rebuilt and its horizontal position does not move, front categories are not pushed out or flashed; whole-page rebuild paths (entering the symbol page, rotation) restore the recorded scroll position instead of returning to the front; the emoji category strip (same rebuild-to-front pattern) records and restores its position too; entering symbols from the number page follows the same rule. Category order and content are unchanged.
- Local build/tests only — not device verified (keyboard reliably closing on app-switch/home and reopening cleanly, no false close on in-app field switches, keyboard staying open and adapting on rotation, every clear entry turning association off with no resurrection and normal regeneration on the next commit, and late symbol categories leaving the tab strip untouched all await real-device retest).

### [0.1.3.7] — 2027-01-02

- 刚启动打字显示数字修复（真机反馈「刚启动的时候打字时会显示数字」）：根因是启动窗口期——词库在后台线程异步加载，加载完成前识别引擎为空，九键组字显示把未锁定段的原始数字串原样拼进组字文本并上送宿主输入框（正常路径本应只显示拼音切分如 ce'shi）。加载完成后旧回调只刷新候选栏、不重推组字，宿主输入框里的数字串要等下一次按键才变。本版未就绪时段只显示已锁定的拼音字母、数字绝不上屏（数字仍留在组字缓冲里，加载完按缓冲重算拼音与候选，尾巴不丢）；词库就绪回调在组字非空时立刻重算并把拼音推给宿主。
- 清空与联想口径对齐（真机反馈「点一下清空就可以关闭联想」）：核对代码确认联想开关启动状态没问题——开关在服务创建时同步读持久化值、默认关，联想词表初始为空，不存在「先按默认开渲染」的启动态问题；点清空能关联想是因为清空路径重置了组字与联想状态。逐路径补齐：长按删除的「清空组字」内部重置旧版漏清联想残留（清完组字后残留联想会在空组字时重新顶出来），本版与既有 clearComposing 同口径一并清联想；组字/输入框文字既有清空口径与长句尾巴规则不变。
- 语音假在听两环修复（真机反馈「语音依旧是假识别」，与 0.1.3.5 结论分开按真机没走通重查）：识别入口、意图参数（语言/部分结果/最大结果数）、结果上屏路径代码核对均为真实接法，假在两个环节——①状态先行：面板一打开、识别服务还没连上就写死显示「正在听」，绑定失败时用户看到的是假在听加空电平条，要等看门狗超时才知道没听上。本版连上之前只显示「准备中」，服务真回就绪回调才切「正在听」。②端上失败收尾过早：设备有端上识别时走端上识别器，失败后只有网络类错误码才改用在线识别器重试；端上没装该语言模型或不支持该语言时系统常回非网络类错误码，旧写法直接收尾、面板一闪就关。本版端上首试任意失败都销毁旧实例、换新会话代数改用在线识别器从零重试一次（迟到回调凭旧代数丢弃，不串进新会话）；另修看门狗：用户说得久超过首个 30 秒时续期再等，不半路掐掉。无识别服务、无麦克风权限仍如实明示原因、不假装在听；结果仍走原上屏口径，不破坏组字与长句尾巴；语音面板仍钉九键总高内不溢出（0.1.3.5 口径不变）。
- 切换屏幕时键盘自动关闭（真机反馈「切换屏幕时自动关闭输入法键盘」），两条路径分开落实：①切到别的 App/回桌面——输入结束（失焦）后延时 450ms 判定、期间没有新输入框开始才由输入法自己收起键盘（0.1.3.4 已有路径保留并回归确认），同 App 内换输入框不误关、组字草稿走既有提交口径；②横竖屏切换（屏幕方向变化）——系统配置变化时方向真的变了就由输入法自己关闭键盘窗口，组字草稿走关闭时的既有提交口径，不依赖宿主自觉调用；清单声明接管 orientation/screenSize 配置变化保证回调可靠到达。方向未定或没变的配置变化不误收。
- 符号分类不往前排（真机反馈「符号选择分类时不要往前排」）：分类顺序定义本身固定（十三类含 0.1.3.2 新增的括号/箭头/装饰/星座/棋牌/天气/单位不随点选重排），往前排的观感来自页签横滑——重建后把选中分类的左沿直接滚到视口最左，选中项像被顶到最前、其余页签跳位。本版按真机补充口径「就是在哪里点的就在哪不用动光标」：点分类后页签条一点不滚，点中哪个分类就停在哪个位置，只切换下方分类内容，点分类动作本身也不碰宿主组字与文字光标（点下方符号上字才走既有上屏规则）；数字页切入符号栏走同一符号页构建路径，同口径生效。符号高度锁定、点按上字、配对符号补全不变。
- 说明：本地测试构建，未经真机验证（刚启动首打是否不再显示数字、点清空后联想是否关净、语音在你机型上端上/在线各自是否可用及面板高度、切 App 与旋屏时键盘窗口是否都可靠关闭均待真机复测）。

### [0.1.3.6] — 2027-01-02

- 刚打开就闪退修复（真机反馈「哦不不不崩溃了」「刚打开就闪退了」）：应用入口 MainActivity 的 buildUi() 末尾把底部书签容器重复挂载了两次（outer.addView(tabContainer) 连写两行），同一个子 View 已有父容器时第二次挂载必抛 IllegalStateException，onCreate 第一次建界面就崩，表现为点开 App 立刻闪退、进不到六页。本版删掉重复的那一行只留一次挂载，并加回归扫描：两个大界面文件里不再出现连续重复 addView。启动回归同查的另一条路径——键盘打开即建窗：IME 的 onCreate/onCreateInputView 没有新增预创建，语音识别器只在点语音时创建且失败有捕获，游戏宿主判定查包信息失败回落非游戏，均未见确定崩点，保持原样。触发操作已确认就是「刚打开」，堆栈依据是重复挂载子 View 本身，不编造其它路径。
- 启动图标路径收尾：新图标空格 pill 原路径带零长度竖线段（v0/v-0），前景与单色图标改成左右半圆弧的干净写法，避免个别系统矢量解析器对退化路径段处理不一致；九宫格键帽布局不变。
- 说明：本地测试构建，未经真机验证（刚打开是否恢复正常、六页布局、语音、游戏小键盘、新图标、键盘打开即建窗均待真机复测）。

### [0.1.3.5] — 2027-01-02

- 语音真识别（真机反馈「语音输入是假的」）：旧路径的系统识别其实没接牢——麦克风音量回调被无视、状态点按秒数假跳、每次回调都整盘重建闪烁；总是先试离线，无离线包的机器首试就网络类失败，又复用已出错的旧识别器重试不起作用；App 主界面已打开时点语音跳来申请麦克风会被静默丢掉；目标 SDK 35 下清单缺识别服务可见性声明，部分机器根本看不到系统识别服务。本版每次点语音从零创建识别器：设备有端上识别才走端上真离线、没有就走系统在线；端上网络类失败销毁后改用在线识别器从零再试一次；音量条按系统 RMS 真电平更新、回调不再整盘重建；补识别服务 `<queries>` 可见性与主界面已打开时的麦克风申请承接；无服务/无权限/取消/失败都如实提示不假装成功，结果仍走原上屏口径、不破坏组字与长句尾巴；面板点「完成」停录取最终结果，点标题栏返回等于取消并关麦（旧写法只换界面、麦克风还在录）。
- 语音面板不出键盘范围（真机反馈二）：旧面板不钉高、临时文字不限高、完成/取消按钮下还有约 248dp 的空滚动区，窗口被撑出键盘区盖到宿主界面。本版语音面板与符号/语言面板同口径钉九键总高，临时长句在面板内滚动区里滚、状态行单行省略，竖横屏与多机型宽度下都不溢出；关闭恢复原布局，不重启皮肤背景视频。
- 游戏小键盘按参考视频改形态 + 游戏门槛（真机反馈「游戏键盘只有在游戏模式下才能起作用」+ 视频「这才是游戏键盘的样子」）：旧版开关一开在任何 App 都弹出，也只是键盘区内的常驻方框。新版照视频形态——方框上方一条 pill（组字区 +「展开」+ 拖动把手，拖把手整块移动并钳在键盘区内），点「展开」临时回全宽普通键盘、「恢复小键盘」条可缩回；工具箱/表情/符号/语言在小键盘模式下同样是 pill 下方的小方块面板、内容区内滚动；工具箱开/关小键盘都弹提示，开启明说「仅在游戏模式下生效」。门槛照视频口径（视频里开启提示即「仅在部分游戏应用中生效」）：新增「游戏模式」手动开关（工具箱与 App 输入设置同名），小键盘只在手动游戏模式、或宿主清单声明为游戏类的 App 里弹出；非游戏场景开开关只待命、回落普通键盘，切普通 App 自动恢复。边界如实说：自动识别只覆盖声明 GAME 类别的 App，未声明的游戏/小游戏/模拟器要手动开游戏模式；方框仍在系统 IME 窗口内——视频里那种盖在游戏画面任意位置的悬浮窗靠的是窗口外机制，安卓普通输入法视图离开不了系统 IME 窗口，做不到的已在报告里明说，不假装真悬浮；键位/候选/上屏行为不变。
- 启动图标换新：「舒写」启动图标从浅米底加五个小键块换成深绿底奶油键帽形拼音九宫格（中键与空格金色，主体落在自适应安全区内），小尺寸下也认得出是九键输入法；补圆形图标与单色主题图标。只换桌面图标，应用名/包名/入口不变，键盘皮肤与 App 六页外观不受影响。
- App 六页布局重排（真机反馈「app 的布局也不咋好看」，只改版式、不动功能与存盘口径）：页标题与区段标题拉开层级；同类项成组进卡片——输入设置按输入/反馈/游戏/隐私/语言/模糊音分组（开关行改为组内分隔线列表）；键盘与皮肤页预设三列成行、自定义四色成组标签、预览与透明度/毛玻璃进卡、背景媒体成组；词库页常用语/自造词行加卡片底色、删除按钮红色、输入框成组留间距；备份恢复页导入导出与隐私分卡、「清除全部本地数据」改红色危险按钮；关于页帮助由一整面墙改为三段说明加键盘种类卡。概览页增加只读当前输入法状态卡（回前台自动刷新，不重建页面、不丢试打字）；内容列宽屏封顶居中；底部书签样式保留（原指定样式），只收大圆角、加大图标与标签、去掉顶部小横杠。键盘皮肤与 App 皮肤拆分口径不变，改版式不连带改键盘皮肤。
- 说明：本地测试构建，未经真机验证（语音在你机型的识别服务上是否可用、端上识别包有无、语音面板实际高度、游戏自动识别覆盖你常玩的游戏与否、手动游戏模式与小键盘手感、新图标在你桌面启动器上的裁切、六页观感与横屏均待真机复测）。

### [0.1.3.4] — 2027-01-02

- 背景预览/真机同源（真机反馈「预览里看着好、实际键盘背景没出来，点一下工具箱回来才显示」）：根因是预览只看设置名就把背景画上、真键盘却按夜间/文件/解码完成二次判断，且图片异步解码期间三栏已按纯色建成不透明、解码回来没人改透明。本版背景生效解析统一为一份纯逻辑（夜间不显媒体、图片缺失落视频、都缺失回纯色、起止秒/透明度/毛玻璃/裁剪只算一次），App 预览与真键盘共用；栏底色按配置即时透明、不再等解码，解码完成/视频就绪时再补刷一次，键盘重开时皮肤签名变了整盘重建，不用再绕工具箱。
- 工具箱按行对齐、标签不切（真机截图反馈）：十二格改十四格后每行四格顶部/底部/高度只由统一格高与边距决定，图标行与标签行各自固定高居中；标签字号按格宽与字体缩放提前算（320–480dp 宽、系统缩放至 1.3 倍下单行完整显示），「自定义皮肤/定制工具栏/帮助与反馈」等长标签不再被切尾或挤出格外。
- 切应用自动收键盘：输入结束（切 App/失焦）后延时 450ms 判定，期间没有新输入框开始才收起；同 App 内换输入框不误关，组字尾巴走既有提交口径不变，回文本框由系统照常重开。
- 横屏与多机型适配：横屏键盘区按屏幕高度预算钳高（钉高面板、调节条、手写与各滚动面板都进同一预算），竖屏钉高口径与 0.1.3.3 完全一致；格宽/字号按实际屏宽_dp 计算，覆盖窄屏到宽屏与高密度/大字体缩放。当前包为安卓版，iPhone 需另做 iOS 版，不在本包内覆盖。
- 繁体真生效（真机反馈「繁体开关开启后并没有打繁体」）：旧开关只变标签、不改输出。本版上屏前统一转换，词级短语优先（头发→頭髮、开发→開發、然后/皇后/见面/台风 等多义字按词定字），字级多义字单出时保持简体避免误转，无收录词组不外推；关开关或非中文模式零改变。
- 中文联想：新增开关（工具箱与 App 输入设置页同名开关），选完中文词/字上屏、无组字时候选区显示以刚上屏词为前缀的可接词（词频序），点任意联想词继续上屏并从该词链式往下接；关开关、英文/外文模式、组字中、面板/翻译态都不显示。
- 游戏小键盘：新增开关，开启时中文九键/笔画改为正方形小方框（宽约屏宽 72%、上限 260dp）放在键盘区内，内容仍是正常九键/笔画布局，候选与打字行为不变，顶部把手可拖动移位（钳在键盘区内）。系统限制：输入法不能离开系统窗口真悬浮到别的 App 上方，本版是窗口内可拖缩小版，真机手感待验。
- 大写双击锁定：拼音全键与英文全键下，单击上档为一次性大写（打一个字母回小写），立刻再点一次锁定连续大写，锁定中单击立即解锁；德文/日文/九键等不进锁定（再点只关一次性）。切换键盘布局/语言时大小写状态清回小写。
- 界面美化（按「根据你的审美把界面美化一下」）：App 设置开关行改为带描边的圆角卡片、卡片圆角加大，标题加微字距；键盘键帽与卡片圆角略放大，工具箱格子统一描边与按下态。只改观感，不动布局尺寸与功能入口。
- 说明：本地测试构建，未经真机验证（背景首帧速度、工具箱十四格在你机上的字号、切应用收起、横屏各面板高度、繁体词表覆盖、联想与小键盘拖动手感、双击锁定手感均待真机复测）。

### [0.1.3.3] — 2027-01-02

- 删底部白色 pill（真机反馈「这个下面是？删掉」）：0.1.3.2 应用底部抽屉书签外有一条白色圆角前板（板面带一道小横杠拉手），盖住六张书签的下半截；本版整条移除该前板，六张书签完整露出、短标签始终可见，选中页上浮与六页入口/跳转不变。
- 长按清空扩围到输入框文字（真机反馈「长按清空输入框中的文字也需要清空」，口径变更：取代 0.1.3.2 的只清组字）：长按删除键先清组字，再用正规输入法接口清输入框里的选区与光标前后已上屏文字（顺序：组字 -> 选区 -> 光标前/后）；系统/编辑器对周围文本的返回有长度上限（单侧取 1024 字，取不到按实测长度删），能清到多少清多少，不假装整框无条件全清，也不绕过接口动宿主数据；宿主空返回或拒绝时只放弃这次输入框清理、键盘不崩。快捷翻译细条里宿主是译文预览不碰，只清组字与细条源文框。手写键盘长按顺序为先清笔迹、再清组字/输入框文字。短按/连按逐字退格不变，键面「长按清空」小提示保留。
- 符号去表情（真机反馈「符号扩充不要有表情」）：按 Unicode Emoji_Presentation 属性逐字核对 0.1.3.2 新增七类（括号/箭头/装饰/星座/棋牌/天气/单位），剔除默认以 emoji 彩色画法呈现的 4 个字符（装饰的 ❤、天气的 ⚡☔⛅）与全部带 VS16 选择符的写法（新增表本就无选择符）；无笑脸/颜文字类字符；星座、棋牌、单位等文字符号类保留类目与代表字符，剔后每类仍非空。原六类（常用/中文/英文/数学/货币/特殊）本版未动——核查其无 Emoji_Presentation 字符，特殊类原有的 ♥☀ 等为文字默认呈现字符、保留原样。
- 崩溃排查（真机反馈「键盘崩溃一次」，无截图无日志）：逐项审 0.1.3.2 新路径后加防御——气泡改到下一消息再弹后，迟到回调新增已分离视图守卫（键视图不在窗口上就不再弹气泡/滑选条），键盘隐藏/失焦时主动撤气泡；候选展开图标就地翻转失败时回落全量重建候选栏而不是冒泡崩溃；长按清空扩围的宿主接口调用逐项防空返回与异常。未定位到确定崩溃行，以上为同路径兜底，不宣称已修复，真机复测时请留意是哪个操作触发的。
- 冻住排查（真机反馈「卡的动不了」，与崩溃分开查）：最可疑段已定位并修——九键多音节单字保底每次按键都重算全部音节的九键码、展开候选可达两千多条且展开时逐个建 View；本版音节九键码改为加载时预计算一次、展开面板改为分段渲染（首段 48 行，点「加载更多候选」往下追加，全部候选仍可达），按键帧不再全量扫描。其余路径（气泡下一消息、符号页签横滑、长按滑选）未见消息自循环或忙等，未定位到其它确定阻塞段。
- 说明：本地测试构建，未经真机验证（底部书签外观、长按清空输入框的实际可清范围与各宿主编辑器差异、符号显示、崩溃与冻住是否复现均待真机复测）。

### [0.1.3.2] — 2027-01-02

- 应用底部键位（真机反馈「应用下面的UI键位设置成这样」）：App 底部由六个文字键改为参考视频的抽屉书签——六张粉彩书签插在底部托盘里，平时只露出图标、标签被托盘前板盖住，选中页书签上浮并露出标签；六页入口与跳转不变，页面全名仍保留在键的无障碍描述里，书签上显示短标签。
- 候选展开卡顿（真机反馈「候选字展开按钮有点卡」）：展开/收起候选只切换面板并就地翻转顶部展开图标（图标视图还在栏上时），不再同一点击内全量重建整个键盘加候选栏两次；展开内容顺序、滚动位置、选词消耗与长句尾巴不变；图标已随栏销毁的边角情况走原全量重建兜底。
- 键盘灵敏度（真机反馈「键盘灵敏度不够」）：复核触摸链后，简单键（无长按动作/长按变体/长按滑选/删除键/空格移位）在按下（ACTION_DOWN）即触发、抬手只消费；带长按滑选、长按变体、删除键与空格移位的键仍按原时限判定，短按行为不变。按下气泡改为下一消息再弹并用 token 防抬手后迟到弹出，振动与音效仍在键动作开头同步发出。
- 符号扩充（真机反馈「符号种类太少，小众的符号也要有」）：符号键盘在原六类基础上新增括号、箭头、装饰、星座、棋牌、天气、单位七类小众符号，点按直接上屏；分类页签横滑（每签至少 52dp 不缩水），符号页总高仍钉九键高不变，数字页进符号栏与返回、成对符号自动补全不变。个别生僻字形在部分字体上可能显示为豆腐块，待真机复核。
- 单字候选全量审计（真机反馈「整为啥没有单独的字」「很多都是有词组没有单独的字」）：根因是多音节主路径（全键多音节、九键主路径）没有首音节单字全量保底，只有隔断/锁定/单音节路径有，分段单字只取前 8~10 名再与整句/补全一起挤 60 条上限，常用字会被截出展开候选（全量审计：427 个有单字的音节、50357 个单字，旧口径每音节只保底 10 名时至少漏 46346 字）。现全键多音节按切分首音节、九键多音节按全部前缀音节码补齐单字（词频序、去重），兜底路径同口径；点选单字只消耗对应音节码长，后面的拼音/数字尾巴原样保留。审计脚本 tools/audit_singles.py 可复现计数，SinglesExpandTest 用真实词库逐音节回归（含 zhengli/zhengshang 的「整」）。
- 长按删除清空（真机反馈「长按删除键一键删除」）：删除键图标上方加小字「长按清空」（与空格键「长按语音」同一小字位），短按/连按退格原行为不变；长按一次清空当前组字全部（音节/锁定段/分隔/双拼原码/韩文态一并清掉），绝不删已上屏正文，无组字时只给反馈不假装清除。九键/全键系（双拼/五笔/外文全键同路径）/笔画/数字页/符号页/手写底行删除键统一带小提示与长按动作（手写键盘长按先清笔迹、无笔迹再清组字）；旧「按住连删」随之移除。
- 说明：本地测试构建，未经真机验证（底部书签外观与六页可达性、展开手感、打字灵敏度与快速连打、新符号显示、单字在展开网格的可达与点选尾巴、长按删除清空手感均待真机复测）。

### [0.1.3.7] — 2027-01-02

- Startup digits fixed (device feedback "typing shows numbers right after startup"): the lexicon loads asynchronously on a background thread, and while the engine is still null the nine-key composing display spliced the raw remaining digit string into the composing text sent to the host (the normal path shows pinyin segmentation such as ce'shi). The load-complete callback also only refreshed the candidate bar, leaving the stale digits in the host field until the next keypress. Now, before the engine is ready, only locked pinyin syllables are displayed and no digits ever reach the host (the digits stay in the composing buffer and are re-segmented once loading finishes, tails preserved); the ready callback immediately recomputes and pushes the pinyin to the host when a composition already exists.
- Clear/association alignment (device feedback "one tap on clear turns the association off"): code audit confirms the association switch itself starts correctly — it is read synchronously from persisted settings at service creation (default off) with an empty association list, so there is no wrong-default first frame; tapping clear worked because the clear path resets composition and association state. Paths are now aligned: the long-press-delete "clear composition" reset previously forgot the stale association list (which resurfaced on empty composition right after clearing); it now clears it like the existing clearComposing path. Existing clear behaviour for composition/host text and long-sentence tails is unchanged.
- Voice "still fake" — two rings fixed (re-audited against real-device failure, separately from the 0.1.3.5 claim): the entry point, recognizer intent (language, partial results, max results) and result commit path are genuinely wired; the fakery was (1) status ahead of reality — the panel showed "listening" before the recognition service had connected, so a failed bind looked like fake listening with an empty meter until the watchdog timed out; the panel now says "preparing" until the service actually reports ready, only then "listening"; (2) on-device failure ended too early — only network-class errors retried with the online recognizer, while a missing on-device language model usually returns non-network codes, so the panel flashed and closed; any first on-device failure now destroys the instance, bumps the session token (late callbacks from the old instance are discarded, never leaking into the new session) and retries once with a fresh online recognizer; the watchdog also re-arms while still listening instead of cutting off a long utterance at 30s. No-service/no-permission cases still say so plainly and never pretend to listen; results keep the existing commit behaviour (composition and long-sentence tails intact), and the voice panel stays pinned within nine-key height (0.1.3.5 behaviour kept).
- Keyboard auto-closes on screen switches (device feedback "close the keyboard when the screen switches"), two paths kept separate: (1) switching apps / going home — after input finishes, a 450ms check closes the keyboard from the IME itself if no new input session started (the 0.1.3.4 path, regression-confirmed); switching fields inside the same app does not close it, and the draft keeps the existing commit behaviour; (2) rotation — when the screen orientation actually changes, the IME closes its own keyboard window (draft settled by the existing hide-time commit path), without relying on the host; the manifest declares orientation/screenSize configChanges so the callback reliably arrives. Undefined or unchanged orientations never trigger a close.
- Symbol categories no longer jump to the front (device feedback "don't move the selected category to the front"): the category order itself is fixed (all thirteen categories, including the 0.1.3.2 additions, never reorder on selection); the jumping came from the tab strip scrolling the selected tab's left edge flush to the viewport start on every rebuild. Per the follow-up device wording ("it stays where you tapped it, don't move the cursor"), selecting a category no longer scrolls the tab strip at all: the tapped tab stays exactly where it is and only the symbol content below switches; tapping a category also never touches the host composing text or text cursor (tapping a symbol below commits through the existing rule). Entering symbols from the number page uses the same builder, so the same rule applies. Symbol height lock, tap-to-commit and paired-symbol completion are unchanged.
- Local build/tests only — not device verified (first-key-after-startup digits, clear-then-association behaviour, voice availability of on-device vs online recognition on your model and panel height, and keyboard closing on both app-switch and rotation all await real-device retest).

### [0.1.3.6] — 2027-01-02

- Crash-on-open fix (device feedback "it crashed" / "it crashes as soon as I open it"): MainActivity.buildUi() added the bottom bookmark container to its parent twice in a row. Adding a child that already has a parent throws IllegalStateException, so the very first buildUi() in onCreate crashed deterministically — tap the App icon, instant crash, never reaching the six pages. The duplicate line is removed (one addView remains) and a regression scan now fails on any consecutive duplicate addView in the two large UI files. The other startup path checked in the same pass — opening the keyboard window — showed no deterministic fault: the IME does not pre-create the speech recognizer on open (it is created fresh, failure-caught, only when voice is tapped), and game-host detection falls back to non-game on package-lookup failure; both left unchanged. The trigger is confirmed ("as soon as I open it"); the evidence is the duplicated addView itself, not an invented stack trace.
- Launcher icon path cleanup: the new icon's space-bar pill used zero-length vertical segments (v0/v-0); foreground and monochrome now use clean side arcs, avoiding inconsistent handling of degenerate segments by some system vector parsers. The 3x3 keycap layout is unchanged.
- Local build/tests only — not device verified (whether the App now opens normally, all six pages, voice, game mini keyboard, new icon, keyboard first window all await real-device retest).

### [0.1.3.5] — 2027-01-02

- Voice input is now real recognition (device feedback "voice input is fake"): the old path never reliably started — RMS volume callbacks were ignored while status dots animated by elapsed seconds and every callback rebuilt the whole keyboard; offline was always preferred so devices without an offline pack failed immediately, and the retry reused the errored recognizer instance; when the App was already open the mic-permission handoff was silently dropped; and with targetSdk 35 the manifest declared no recognition-service visibility, so some devices could not see the system service at all. Each voice tap now creates a fresh recognizer: on-device recognition where the device offers it (API 31+), otherwise the system online recognizer; a network-class failure of the on-device recognizer destroys it and retries once with a fresh online instance; the meter follows real RMS levels and callbacks only refresh the panel in place; service `<queries>` visibility and the already-open mic request are handled; no-service/no-permission/failure/cancel are reported plainly without pretending success, commit behaviour (composition and long-sentence tails) is unchanged, and the title back button now cancels and stops the microphone instead of only swapping the panel.
- Voice panel stays inside the keyboard (second half of the voice feedback): it is now pinned to nine-key height like the symbol/language panels, long partial text scrolls inside the panel, the status line ellipsizes, and landscape/multi-width stays clamped; closing restores the layout without restarting skin background media.
- Game mini keyboard reshaped after the reference video + game gate (device feedback "the game keyboard should only work in game mode" plus the video "this is what the game keyboard looks like"): the box gains a pill bar on top (composition field + Expand + drag handle for moving the whole box, clamped inside the keyboard area); Expand temporarily restores the full-width normal keyboard and a restore chip shrinks it back; toolbox/emoji/symbol/language panels open as small boxed panels under the same pill in mini mode; toggling from the toolbox toasts a hint, stating on enable that it only takes effect in game mode. Gate as in the video (its enable toast likewise says it only works in some game apps): a new manual Game mode switch (toolbox + App); the mini keyboard only appears in manual game mode or when the host App declares the GAME category, otherwise it stays armed-but-hidden and falls back to the normal keyboard, and switching to a normal App restores the normal keyboard. Honestly: auto-detection covers only apps whose manifest declares the GAME category — undeclared games/mini-games/emulators need the manual switch; the box remains inside the system IME window — the float-anywhere overlay in the video relies on out-of-window mechanisms an ordinary Android IME view does not have, so that part is not faked; key layout/candidates/commit behaviour are unchanged.
- New launcher icon: deep-green background with a cream keycap-shaped 3x3 pinyin grid (gold centre key and space bar) inside the adaptive safe zone, readable at small sizes; round icon and monochrome themed icon added. App name/package/entry and both skins are unaffected.
- App six-page layout rearranged (layout only — features and storage untouched): clear page vs section title hierarchy; same-kind items grouped into cards (input settings by input/feedback/game/privacy/language/fuzzy with in-card dividers; skin presets three per row, custom colours in labelled groups, preview and alpha/frost carded; lexicon rows carded with red delete buttons and spaced form cards; backup import/export vs privacy cards with a red danger button for clear-all; help split from one wall of text into short sections). The overview page gains a read-only current-IME status card refreshed on resume without rebuilding the page or losing trial text; the content column is width-capped and centred on wide screens; the bookmark tab bar form (your earlier specified style) is kept, polished only (rounder top corners, larger icons/labels, dash removed). The keyboard-skin/App-skin split is unchanged.
- Local build/tests only — not device verified (speech service and on-device pack on your device, actual voice panel height, whether auto game detection covers your games, manual game-mode and mini-keyboard feel, new icon under your launcher, all six pages and landscape await real-device retest).

### [0.1.3.4] — 2027-01-02

- Skin background preview/device alignment (device feedback: preview looked fine but the real keyboard showed no background until a toolbox round-trip): the preview used to judge by setting names while the real keyboard re-judged by night mode/file/decoding, and bars built opaque during async image decode were never made transparent afterwards. Background resolution is now a single pure function shared by the App preview and the real keyboard (night hides media, missing image falls back to video, both missing falls back to solid colour, and range/alpha/frost/crop are computed once); bar backgrounds go transparent from configuration (not from decode completion) and are refreshed when the image/video is ready, and reopening the keyboard rebuilds when the skin signature changed.
- Toolbox rows aligned, labels uncut (device screenshot): with 14 cells every row of four shares one cell height and margins, icon and label rows have fixed heights, and label sizes are computed from cell width and font scales (single line at 320–480dp widths and system scale up to 1.3x), so long labels (custom skin / custom toolbar / help & feedback) are no longer truncated or squeezed out of their cells.
- Auto-hide on app switch: after input finishes (app switch / focus loss) the keyboard hides after a 450ms check if no new input session started in between — switching fields inside the same app does not misfire, composition tails keep the existing commit behaviour, and the system reopens the keyboard normally when a field is focused again.
- Landscape and multi-device adaptation: in landscape the keyboard area is capped by a screen-height budget (pinned panels, adjust strip, handwriting and scroll panels share it) while portrait pinned heights are unchanged from 0.1.3.3; cell widths and label sizes derive from real dp widths across narrow screens, high densities and large font scales. This package is Android-only; an iPhone build would be a separate iOS port and is not claimed here.
- Traditional Chinese actually converts (device feedback: the switch only changed its label): committed text is now converted before insertion, with word-level phrases winning (头发→頭髮, 开发→開發, and polyphonic 后/面/台 by word), ambiguous single characters staying simplified to avoid wrong conversions, and unlisted combinations left as-is. Off, or non-Chinese modes, change nothing.
- Chinese association: a new switch (toolbox and the App input-settings page) — after a Chinese word/character is committed with no composition active, the candidate bar shows continuations starting with it (frequency order); tapping one commits it and chains from that word. It stays hidden when off, in foreign modes, while composing, in panels, or in translate mode.
- Game mini keyboard: a new switch turns Chinese 9-key/stroke into a square-ish small box (about 72% of screen width, capped at 260dp) inside the keyboard area with the normal layout, candidates and typing behaviour, draggable by its top handle (clamped inside the area). Platform limit stated plainly: an IME cannot truly float over other apps outside the system IME window, so this is a draggable in-window mini keyboard; on-device feel is still to verify.
- Double-tap caps lock: on the pinyin full keyboard and the English keyboard, one tap gives one-shot uppercase (back to lowercase after a letter), a quick second tap locks continuous uppercase, and a tap while locked unlocks immediately. Other layouts (German/Japanese/9-key…) never lock — the second tap just cancels the one-shot. Changing layout/language resets the case state.
- Interface polish (per request to beautify by judgement): App setting rows are now bordered rounded cards with larger radii and slightly tracked titles; key caps and cards are a touch rounder and toolbox cells share one stroke/pressed treatment. Appearance only — sizes and entries unchanged.
- Note: local test build, not yet verified on a real device (first-frame background speed, toolbox label sizes on your phone, app-switch hiding, landscape panel heights, traditional coverage, association and mini-drag feel, and caps-lock feel all await on-device retesting).

### [0.1.3.3] — 2027-01-02

- Removed the bottom white pill (device feedback "这个下面是？删掉"): the 0.1.3.2 drawer-bookmark bar had a white rounded front plate (with a small handle dash) covering the lower half of the six bookmarks; this release removes that plate entirely, so all six bookmarks show in full with their short labels always visible, while the selected-page raise and all six page entries/jumps are unchanged.
- Long-press clear widened to the input field (device feedback; supersedes the composition-only clear of 0.1.3.2): long-pressing delete clears the composition first, then the selection and the already-committed text around the cursor in the host field via the regular IME APIs (order: composition -> selection -> before/after cursor). Editors cap how much surrounding text they return (1024 chars per side requested here; whatever is actually returned is deleted), so this clears as much as the host exposes rather than unconditionally emptying an arbitrary field, and it never bypasses IME APIs to touch host data; an empty return or a refusing host only abandons that host cleanup and never crashes the keyboard. In quick-translate strip mode the host holds the translation preview and is left alone — only the composition and the strip source box are cleared. On the handwriting keyboard the order is strokes first, then composition/field text. Short-tap backspace is unchanged and the "长按清空" hint stays.
- Symbols without emoji (device feedback): the seven categories added in 0.1.3.2 were audited character by character against Unicode's Emoji_Presentation property; 4 emoji-presenting characters were removed (❤ from decorations; ⚡☔⛅ from weather), no VS16 emoji-presentation sequences exist in the new tables, and there are no smiley/kaomoji characters. Text-symbol categories (constellation, cards/chess, units, etc.) keep their entries and every new category is still non-empty after the removals. The original six categories are untouched in this release — audited to contain no Emoji_Presentation characters; text-default symbols there (e.g. ♥☀ in Special) stay as they were.
- Crash audit (device feedback "键盘崩溃一次", no screenshot or log): the 0.1.3.2 paths were reviewed one by one and hardened — the deferred (next-message) key bubble and slide-strip callbacks now bail out when their key view is detached, the bubble is dismissed on hide/finish, the in-place expand-icon flip falls back to a full candidate-bar rebuild instead of propagating, and every host-text call in the widened long-press clear tolerates null/throwing hosts. No definite crashing line was identified, so these are same-path guards, not a claimed fix; if it recurs on device please note which action triggered it.
- Freeze audit (device feedback "卡的动不了", investigated separately from the crash): the prime suspect was found and fixed — the 9-key multi-syllable single-character guarantee recomputed every syllable's T9 code on each keypress and the expanded panel materialised 2,000+ candidate views at once. Syllable T9 codes are now precomputed once at load, and the expanded panel renders in chunks (48 rows first, "load more" appends; every candidate stays reachable). No message self-loop or busy-wait was found in the bubble, symbol-tab or long-press slide paths.
- Note: local test build, not yet verified on a real device (bottom-bookmark appearance, how much field text a long-press actually clears in each host editor, symbol display, and whether the crash/freeze recur all await on-device retesting).

### [0.1.3.2] — 2027-01-02

- App bottom bar (device feedback): the six text tabs become the reference video's drawer-bookmark tray — six pastel bookmarks sit in a bottom tray, unselected ones show only their icon above the tray front (labels hidden behind it), and the selected page's bookmark rises to reveal its label. All six page entries and jumps are unchanged; full page names remain in accessibility descriptions and short labels show on the bookmarks.
- Candidate expand lag: expanding/collapsing now toggles the panel and flips the existing expand icon in place when that view is still attached, instead of fully rebuilding the whole keyboard plus the candidate bar twice in one tap. Expanded order, scroll position, pick consumption and long-sentence tails are unchanged; the rare case where the icon view was destroyed with the bar falls back to the original full rebuild.
- Touch sensitivity: after re-auditing the touch chain, simple keys (no long-press action, long-press variants, slide selection, the delete key (long-press clear) or space-slide) fire on ACTION_DOWN and consume the release, instead of waiting for release. Keys with those behaviours keep their original timing and short-press behaviour. The key bubble is posted to the next message with a token guard against late display after release; vibration and keypress sound still fire at the start of the key action.
- Symbols: seven niche categories (brackets, arrows, decorations, constellation/zodiac, cards & chess, weather, units) are added on top of the original six, tapped to commit directly. Category tabs scroll horizontally (each at least 52dp, never shrunk) while the symbols page keeps the pinned 9-key height; numeric-page entry/return and paired-symbol auto-completion are unchanged. A few niche glyphs may render as tofu in some fonts and await on-device review.
- Single-character candidates, full audit (device feedback: "zhengli has phrases but no standalone 整"): the multi-syllable main paths (full-key multi-syllable, 9-key main path) had no full first-syllable single-character guarantee (only separator/locked/single-syllable paths did), so segment singles kept only the top 8-10 and then competed for the 60-candidate cap, cutting common characters out of the expanded grid (audit over the real lexicon: 427 syllables with singles, 50,357 single characters, at least 46,346 would be cut under the old top-10 guarantee). Full-key multi-syllable input now completes the segmentation's first syllable and 9-key input completes every prefix syllable code (frequency order, de-duplicated), with the fallback path on the same rule; picking a single character consumes only its syllable/code length and leaves the following pinyin/digit tail intact. tools/audit_singles.py reproduces the counts; SinglesExpandTest regresses every syllable on the real lexicon (including 整 for zhengli/zhengshang).
- Long-press delete to clear (device feedback): a small "长按清空" (long-press to clear) hint now sits above the delete icon (same small-label slot as the space key's voice hint). Short taps and repeated taps still backspace exactly as before; one long press clears the whole current composition (syllables, locked segments, separators, double-pinyin raw code, Hangul state) and never deletes text already committed to the host; with no composition it only gives feedback and clears nothing. The 9-key, full-key family (double-pinyin/Wubi/foreign share the builder), stroke, numeric page, symbols page and handwriting bottom row all carry the same hint and long-press action (handwriting long-press clears strokes first, then the composition); the old hold-to-repeat delete is removed.
- Note: local test build, not yet verified on a real device (bottom-bookmark appearance and page reachability, expand feel, typing sensitivity and fast typing, new-symbol display, expanded-grid single-character reachability and tail preservation, and long-press-delete clearing all await on-device retesting).

### [0.1.3.1] — 2027-01-02

- 快捷翻译：细条和宿主实时组字流程保持不变；源语言与目标语言都可选中文、英语、德语、日语、韩语，自动检测仍可用，五种语言任意不同语言方向都能选并支持互换。德语/日语键盘下工具箱入口、当前组字取词及方向建议纳入回归；切换语言保留源文，ML Kit 无端上模型时沿用明确报错、不伪造译文；键盘区域高度继续锁定，不退回大面板。
- 德文/日文全键：服务实际渲染路径直接使用德文 QWERTZ、日文罗马字 QWERTY 行定义；德文 ä/ö/ü/ß 通过 a/o/u/s 长按滑选，不增独立变音键行；日文仍为罗马字转假名，包含 nn 解析修正。
- 语言面板/顶栏：非中文全键顶栏不再误显示「九键」；语言面板固定九键总高，内容内部滚动，切换语言不抬高键盘区域。
- 皮肤快捷入口：工具箱「皮肤」短按继续循环预设；长按先按原有口径结算组字，再通过新任务方式打开应用「键盘与皮肤」页，失败时明确提示。长按滑选与普通短按分开处理。
- 皮肤效果与裁剪预览（真机反馈合并）：自定义皮肤新增背景透明度、背景毛玻璃浓度、按键透明度（最低 30% 保可读）、按键毛玻璃浓度四项，背景与按键分别可调、持久保存，应用「键盘与皮肤」页与键盘内面板改同一份设置（Store 键盘侧键）；背景毛玻璃以系统实时模糊（RenderEffect）为主、乳白罩叠加，模糊不可用时只剩乳白罩如实降级，无背景时对纯色底无变化文案明示。图片导入后先进待裁剪流程：应用页真键盘样式实时预览上拖动平移、双指捏合或拉取景缩放滑杆定取景（默认铺满完整画面、不擅自裁切，保存后键盘显示与预览同口径），视频背景另有空间裁剪与起止秒截段并存（秒数定时间、裁剪定画面哪一块，共用 BgCrop 变换）；实时预览含已存背景帧、裁剪、透明度/毛玻璃、四色与按键底色文字，滑杆动即变。
- 皮肤分离（真机反馈「为什么 app 的皮肤也跟着变」）：根因是 MainActivity 旧 currentSkin() 直接读取键盘侧设置（预设/四色/夜间）重绘 App 六页。现拆为两套独立存储：键盘皮肤只读写键盘侧键（skin/custom_*/skin_bg_*/night 等），App 外观只读独立键 app_skin_preset（默认宣纸）；一次性迁移只给 App 键补默认值、键盘键逐字保留不丢失、不互相抄值。长按键盘皮肤按钮进应用页改的是键盘皮肤，改动中 App 页面本身配色不变，预览只预览键盘。
- 主键盘键跟随皮肤（真机反馈「这几个按钮怎么不跟着变颜色」）：旧口径主键盘字母/数字键直用各预设近纯白的 keyBg，换肤几乎不变色（功能键走 funcKeyBg 已变色）。现 keyView 单一路径（九键、全键中英德日韩、双拼、五笔、笔画、数字页、手写底行与空格共用）统一走 Skin.keyColorFor：主键为 keyBg 与 funcKeyBg 一半混合（保透明度 alpha），预设色调、自定义按键底色、透明度/毛玻璃同源作用于主键与功能键；按下气泡同步。
- 说明：本地测试构建，未经真机验证（德日键盘、长按变音、快捷翻译端上模型与实际译文、皮肤长按跳转和组字/尾巴保持、裁剪手势与预览一致性、透明度/毛玻璃观感、换肤后主键颜色均待真机测试）。

### [0.1.3.0] — 2027-01-02

- 修复（真机反馈）：数字键盘切不到符号栏——页面判断里数字页排在符号页前面，而数字页「符」键只置符号页标志、不清数字页标志，点了仍停在数字页。本版字母页/数字页/符号页三页切换统一走 KbPages 纯逻辑：符号页优先显示，进符号页保留数字页来路，符号页「返回」回数字页或字母页（键面说明按来路显示「返回数字键盘/返回字母键盘」），数字页「返回」回字母页，宿主数字输入框同样能进符号页再返回数字页；中文九键/全键、英文、德文、日文、韩文、笔画、双拼、五笔进入数字页后点「符」共用同一数字页与同一切换逻辑，都能切到符号栏。切换只翻页面标志、不碰正在组的字与长句尾巴，键盘区仍钉九键总高不变；切换语言/键盘模式时三页标志一并重置回字母页。回归测试覆盖符号优先、三页互切与来路返回、各布局入口共用路径、各高度缩放下总高不变
- 重做（真机反馈）：快捷翻译按参考视频改为细条形态：工具箱打开细条，语言标签弹窗、源文框、关闭/确认；打字进源文框，整句实时重译并以组字显示在宿主，确认定稿、关闭不丢字，切换语言保留源文，键盘区不抬高。0.1.3.0 初版仅提供中英/中日/中韩，随后 0.1.3.1 已扩展为中、英、德、日、韩五种语言均可选择为源/目标并互换；ML Kit 仍在端上运行，首次需下载模型，无模型或下载失败时明确报错，不编造译文，上限 2000 字。
- 修复（真机反馈）：德文/日文全键不对——德文第一行数字角标旧代码写死 QWERTY 串，z 长按没有「6」、第三行 y 反而误带「6」，本版角标按本布局第一行键位从左到右配 1–0（德文 z=6、u=7、i=8、o=9、p=0，y 无角标），行序是既定 QWERTZ（qwertzuiop / asdfghjkl / yxcvbnm，10/9/7 键），ä/ö/ü/ß 等仍走字母长按滑选、英文式主行符号角标与底行逗号长按拼写开关保持，句号键不挂拼写切换；日文全键定死为罗马字全键盘（与英文同行序骨架，无独立日文九键——九键只属中文，日文输入结果即罗马字→假名路径），修掉上档键失效（旧代码无视 shift：键面卡成大写再也按不回来、组字却永远小写），第一行罗马字补上 1–0 数字长按角标，主行/第三行不套英文符号角标；顺带修罗马字转假名的 nn 解析（konnichiha 不再被吞成「こんいちは」，正确出「こんにちは」；henna→へんな、词尾 kann→かん）。回归测试逐键断言德/日三行键序、德文数字角标位置、变音滑选顺序、日文罗马字转假名与大写输入
- 说明：debug 测试构建，未经真机验证（数字页切符号栏、符号页返回去向与高度、快捷翻译细条的取字/重译/确认手感与模型首次下载、德文/日文全键键面均待真机复测）

### [0.1.2.9] — 2027-01-02

- 新增（真机反馈补齐）：工具箱加「快捷翻译」——此前它只写在功能清单里、工具箱里根本没有入口，本版真正接入。取词顺序为当前组字（可读文本）→ 宿主选区文字，两者都没有时面板明确提示先组字或选中文字；面板内可切换源语言（自动/中文/English/Deutsch/日本語/한국어 点按循环）与目标语言（五种语言点按循环），并有一键互换源↔目标的按钮；切换语言、互换、改目标后重译时已输入/已取到的源文不变、不丢字；上次选定的源/目标语言持久保存，下次打开沿用，目标语言从未选过时按当前键盘语言给初始建议（中文键盘→英文、外语键盘→中文）。源文可用面板内「改源文」迷你键盘编辑拉丁字母文本；中文/日文/韩文源文经组字或选区取得
- 引擎：ML Kit 端上翻译（com.google.mlkit:translate，端上模型、零密钥、不把文字发往第三方翻译服务）。每个语言对首次使用需联网下载模型，之后离线可用；模型下载失败、该语言对无端上模型、无 Google Play 服务时面板明确报错并提示换语言对（可经英文中转），不假装成功、不编造译文。仓库自带 cedict.tsv 实测只有拼音+词+词频 3 个字段、没有英文释义，所以不拿它拼凑词典释义冒充翻译；长句整句翻译由端上模型逐句处理（上限 2000 字，超长明确提示缩短）。源语言自动检测为脚本粗判（假名→日文、韩文字符→韩文、汉字→中文、拉丁字母按变音符号与常见词粗判英/德），判错可手改语言
- 高度锁定（真机反馈）：键盘区高度统一钉在九键总高（52dp×高度缩放+5dp 间距，四行）——中文九键/全键、英文、德文、日文、韩文、双拼、五笔、笔画、数字页、符号页构造上同为四行，服务层按 KeyboardGeometry.pinnedAreaHeightDp 显式定高，多语言键盘切换时键盘区域不再抬高、底边不动；快捷翻译面板在加载中/成功/失败/无文本/切换或互换语言的任何状态下只在这一高度内滚动替换内容，打开/关闭不跳高（组字时顶部候选栏也保持原来的两行高）；符号面板同样钉在九键总高（网格行高收紧后在锁定高内滚动）。半屏/全屏手写仍按书写区设计高度（全屏手写按定义是输入法窗口内的大书写区），不在本次锁定清单内
- 说明：debug 测试构建，未经真机验证（ML Kit 模型首次下载与实际译文、Google Play 服务可用性、各键盘与翻译面板高度是否完全不变，均待真机复测；APK 只打包 arm64-v8a/armeabi-v7a 两种 ABI 的 ML Kit 原生库，x86 模拟器不可直接安装本 APK）

### [0.1.2.9] — 2027-01-02

- New (real-device feedback): the toolbox gains Quick Translation — it previously existed only in the feature list with no toolbox entry at all. Source text comes from the current composition (readable text) first, then the host selection; with neither, the panel says so plainly. The panel can switch the source language (Auto/Chinese/English/Deutsch/日本語/한국어, tap to cycle) and the target language (five languages, tap to cycle), and has a one-tap swap (⇄) button; switching languages, swapping, or re-translating after a target change keeps the entered/fetched source text intact. The last chosen source/target languages persist and are reused next time; a never-chosen target defaults by the current keyboard language (Chinese keyboard → English, foreign keyboard → Chinese). "Edit source" reopens a mini keyboard inside the panel for Latin-script text; Chinese/Japanese/Korean source text is taken from composition or selection
- Engine: ML Kit on-device translation (com.google.mlkit:translate — on-device models, no key, text is never sent to a third-party translation service). Each language pair downloads its model online on first use and then works offline; model-download failure, a pair with no on-device model, or missing Google Play services are reported explicitly in the panel with a hint to switch pairs (e.g. via English) — never silently faked. The bundled cedict.tsv was verified to hold only pinyin+word+frequency (3 fields, no English glosses), so no dictionary-gloss feature is fabricated from it; sentences are handled by the on-device models (2,000-character cap, with an explicit shorten prompt beyond that). Auto source-language detection is a script heuristic (kana→Japanese, Hangul→Korean, Han→Chinese, Latin script judged English/German by diacritics and common words) and can be overridden manually
- Height lock (real-device feedback): the keyboard area is pinned to the 9-key total height — Chinese 9-key/full-key, English, German, Japanese, Korean, shuangpin, Wubi, stroke, the numeric page and the symbols page are all four rows by construction, and the service now sets the area height explicitly (KeyboardGeometry.pinnedAreaHeightDp), so switching languages/keyboards no longer raises the keyboard area. The quick-translation panel (loading/success/error/empty, language switches and swaps) only replaces content by scrolling inside that same height, and opening/closing it (including the two-row candidate bar while composing) does not change the window height; the symbols panel is pinned the same way. Half/full-screen handwriting keeps its writing-area heights (full-screen handwriting is by definition a large writing area) and is outside this lock list
- Note: debug test build, not yet verified on a real device (first model downloads and actual translation quality, Google Play services availability, and all keyboard/panel heights await on-device retesting; the APK bundles ML Kit native libraries for arm64-v8a/armeabi-v7a only, so x86 emulators cannot install it directly)

### [0.1.3.1] — 2027-01-02

- Quick Translation: keeps the video-matched strip and live host composition. Both source and target selectors now offer Chinese, English, German, Japanese and Korean; any distinct pair can be selected or swapped, with Auto source detection retained. The toolbox entry, current-composition capture and direction suggestion are covered for German and Japanese keyboard states. Switching languages preserves source text; unavailable on-device ML Kit models remain an explicit error, never a fabricated result. The keyboard area stays height-locked; this does not revert to the large panel.
- German/Japanese full keyboards: the service's actual rendering path uses the German QWERTZ and Japanese romaji QWERTY row definitions. German ä/ö/ü/ß are selected by long-press sliding on a/o/u/s, without adding a separate umlaut row; Japanese remains romaji-to-kana, including the nn parsing fix.
- Language panel/top bar: non-Chinese full keyboards no longer display the incorrect “9-key” label. The language panel stays within the 9-key total height and scrolls internally, so switching does not raise the keyboard area.
- Skin shortcut: short-pressing the toolbox Skin button still cycles presets; long-press commits composition through the existing path and opens the app's Keyboard & Skin page in a new task, with a clear message if launching fails. Long press is separated from ordinary short press and letter-key accent selection.
- Skin effects, crop and live preview (merged real-device feedback): custom skin gains four persisted settings — background opacity, background frosted-glass strength, key opacity (30% readability floor) and key frost — adjustable separately for background and keys, shared between the in-app Keyboard & Skin page and the in-keyboard panel (keyboard-side Store keys). Background frost uses system real-time blur (RenderEffect) plus a milky overlay, degrading honestly to the overlay alone where blur is unavailable, and stating that it has no visible effect on a plain-color background. Imported images go through a crop-first flow: drag/pinch/zoom-slider on the true-keyboard-style live preview in the app sets the framing (default shows the full frame, nothing auto-cropped), and saving applies that exact framing to the keyboard; videos keep their time-segment trim and gain separate spatial cropping, both sharing one BgCrop transform. The live preview shows the saved background frame, crop, opacity/frost, custom colors and key faces, updating as sliders move.
- Skin separation (real-device feedback "why does the app skin change too"): the root cause was MainActivity's old currentSkin() reading keyboard-side settings (preset/four colors/night) to repaint all six app pages. Storage is now split: keyboard skin reads/writes only keyboard keys (skin/custom_*/skin_bg_*/night, etc.), while the app appearance reads only the independent app_skin_preset key (default Xuan paper). The one-time migration only initializes the app key to its default and preserves every keyboard key verbatim, copying nothing across. Long-pressing the keyboard skin button opens the in-app page to edit keyboard skin; the app page itself does not recolor, and the preview previews the keyboard only.
- Main keys follow the skin (real-device feedback "why don't these keys change color"): main letter/digit keys previously used each preset's near-white keyBg directly, so changing skins barely changed them while function keys (funcKeyBg) did. All main keyboards (9-key, full-key EN/DE/JA/KO, shuangpin, Wubi, stroke, numeric page, handwriting bottom row and space) now share the single keyView path through Skin.keyColorFor — main keys blend keyBg with funcKeyBg halfway preserving alpha — so preset tint, custom key color, opacity and frost apply to main and function keys alike; the press bubble follows too.
- Note: local test build, not yet verified on a real device (German/Japanese keys, long-press accents, on-device translation models and output, skin long-press navigation with composing text and host tail preservation, crop gestures and preview parity, opacity/frost appearance, and main-key colors after skin changes still need device testing).

### [0.1.3.0] — 2027-01-02

- Fixed (on-device feedback): the numeric page could not switch to the symbols page — page resolution checked the numeric page before the symbols page, and the numeric page's 符 key set the symbols flag without clearing the numeric flag, so tapping it stayed on the numeric page. Letter/numeric/symbols page switching now goes through one pure-logic state machine (KbPages): the symbols page resolves first, entering it keeps the numeric page as the return origin, the symbols page's Back returns to the numeric page or the letter page (its description reads 返回数字键盘/返回字母键盘 by origin), the numeric page's Back returns to the letter page, and host numeric fields can enter symbols and return the same way. Every layout that reaches the numeric page (Chinese 9-key/full-key, English, German, Japanese, Korean, stroke, shuangpin, Wubi) shares the single numeric page and these transitions, so 符 works from all of them. Switching flips page flags only — compositions and long-sentence tails are untouched, the keyboard area stays pinned to the 9-key total height, and language/keyboard-mode changes reset all three page flags. Regression tests cover symbols-first resolution, three-page round trips with origin return, the shared entry path for every layout, and unchanged total height at every height scale
- Redone (on-device feedback): Quick Translation follows the reference video's strip form: a toolbox entry opens the language label, source field and Close/Confirm strip; typing goes into the source field, the full sentence is retranslated live into host composition, Confirm commits, Close preserves text, language changes retain the source, and keyboard height stays fixed. The initial 0.1.3.0 build offered only Chinese/English, Chinese/Japanese and Chinese/Korean; 0.1.3.1 expands source and target selection to all five available languages (Chinese, English, German, Japanese and Korean), with swap. ML Kit remains on-device; first use downloads a model and unavailable models/download failures are reported, never fabricated; 2,000-character cap.
- Fixed (on-device feedback): German/Japanese full keyboards — German top-row digit corners were computed from a hard-coded QWERTY string, so z had no "6" corner and the third-row y wrongly carried one; corners now follow each layout's own top row left-to-right as 1–0 (German z=6, u=7, i=8, o=9, p=0; y has none), on the established QWERTZ rows (qwertzuiop / asdfghjkl / yxcvbnm, 10/9/7 keys), with ä/ö/ü/ß still via long-press slide and the comma long-press spelling toggle unchanged (the period key never carries it). The Japanese full keyboard is pinned down as a romaji full keyboard on the English skeleton (there is no separate Japanese 9-key — 9-key is Chinese-only; Japanese input is the romaji→kana path): its dead Shift key is fixed (labels previously stuck uppercase while composition stayed lowercase), top-row romaji keys gain the 1–0 digit corners, and home/third rows do not inherit English symbol corners. The romaji→kana nn rule is also fixed (konnichiha no longer collapses to こんいちは; henna→へんな, word-final kann→かん). Regression tests assert the German/Japanese row sequences key by key, German corner positions, accent slide order, and romaji→kana conversion including uppercase input
- Note: debug test build, not yet verified on a real device (numeric-to-symbols switching, symbols-page return targets and heights, quick-translation strip feel and first model downloads, and German/Japanese key faces all await on-device retesting)

### [0.1.2.8] — 2027-01-02

- 纠正：拼写模式位置改对——撤掉外文键盘第三行单独的「拼写」键（字母恢复整宽正常布局），拼写模式与逗号合并到同一个键：英文/德文底行逗号键短按照常打逗号，长按切换拼写开/关，键面小字标「拼写开 / 拼写关」、切换时 Toast 复核当前状态，切换前正在组的外文字符串原样上屏不丢字；双拼/五笔/日韩维持原样。回归测试覆盖：长按切换真值表与键面状态、开关下组字出候选/直接上屏的行为切换、改段与长句尾巴不被破坏
- 新增：爬虫真跑入词——50 篇中文维基文章（种子见 tools/crawler/seeds_zh_wiki.txt）经 lexicon_suite 抓取（内置 robots/限速/同源/大小上限）、jieba 分词 + PMI/熵新词发现得到 6896 条简体词条，再严格后过滤（舒写已有词、长度 2–6 外、首尾功能字、原始命中 <5、含多音字且短语词典核对不上者全丢）留 402 条真新词转入 boost.tsv；rime/jin_lexicon.simp.dict.yaml 同步为过滤后导入集，爬虫源码（附 OpenCC 配置名兼容修复）、种子、过滤脚本归档在 tools/crawler/
- 评估未导入：jieba 词典与 THUOCL 都无拼音字段，按「全字唯一读音 / 短语词典逐字核对」算清可安全给拼音数（jieba 80388+14770 条、THUOCL 32390 条），但低频长尾词多、THUOCL 许可口径有歧义，本批不批量灌、只留评估结论（见 docs/DATA_SOURCES.md 与 tools/crawler/README.md）；舒写仍是自研 Kotlin 拼音引擎，不换 librime
- 说明：debug 测试构建，未经真机验证（长按逗号切拼写、新词候选位置均待真机复测）

### [0.1.2.7] — 2027-01-02

- 修复（真机截图）：传了皮肤背景图片/视频后，背景溢出键盘底边、盖到键盘下方宿主界面上播放，键本身不透明看不到背景——根因是背景子视图用 MATCH_PARENT 挂普通 FrameLayout 测窗口高，父容器按屏幕上限量背景、图片固有高度把 IME 窗口撑到满屏高，键盘内容顶在窗口顶部。改为专用 SkinBackgroundFrame：先量键盘本体包高定窗口高，图片/视频背景只取本体测到的尺寸并 clipChildren 裁在键盘内容区内，键盘底边贴屏幕底；选择/移除背景、隐藏显示键盘、快速打字与调高都不溢出、不重启播放（防重入键不变）
- 新增：爬虫词库接入（lexicon_suite.py 产出 → 双路交付）——给 Rime 用户的 `rime/my_keyboard.dict.yaml` 主词典（import_tables 引自备的 cn_dicts/8105、cn_dicts/base 与 jin_lexicon.simp，文件头注明 cn_dicts 需自下载、rime-ice 为 GPL 且其文件不捆进本仓库，方案里设 translator/dictionary: my_keyboard 再重新部署）；给舒写自己的 `tools/import_crawler_lexicon.py`，把同一份爬虫产出（jin_lexicon.simp.dict.yaml / merged_lexicon.csv / lexicon_state.json）转成原生词库格式（无空格拼音\t词\t词频、ü→v、音节数=字数与音节表双校验、与现有词库去重取大）写入 boost.tsv，不引入任何 rime-ice 词表。舒写不是 Rime：它是本仓库自定义 Kotlin 拼音引擎（engine/Lexicon.kt 的 Lexicon.load 从 assets 的 lexicon.tsv+cedict.tsv+unihan.tsv+boost.tsv 合并加载）。本次入库存入爬虫包 reviews 里的种子三条（桂枝汤为原词库没有的新词、长恨歌/阿胶为正确读音加权）——爬虫 zip 本身只含生成代码无产出数据文件，真正跑完爬虫后用同一脚本批量导入即可
- 说明：debug 测试构建，未经真机验证（新词条在真机候选中的位置待复测）

### [0.1.2.7] — 2027-01-02

- Fixed (on-device screenshot): after setting a skin background image/video, the background overflowed below the keyboard and played over the host UI under it, while the keys themselves stayed opaque — root cause: the background views were MATCH_PARENT children of a plain FrameLayout, so measuring the wrap-content window measured the background against the screen-height cap and the image's intrinsic height stretched the IME window to full-screen height with the keyboard content pinned at its top. The root is now a dedicated SkinBackgroundFrame: it measures the keyboard body first (window height wraps the content), sizes the image/video background to exactly the body's measured size, and clips children to the keyboard area, so the keyboard's bottom edge sits on the screen bottom; picking/removing a background, hiding/showing the keyboard, fast typing and height adjustment neither overflow nor restart playback (the anti-reentry key is unchanged)
- New: crawler lexicon integration (lexicon_suite.py output, delivered both ways) — for Rime users, `rime/my_keyboard.dict.yaml` (import_tables pulls your own cn_dicts/8105, cn_dicts/base and jin_lexicon.simp; the header notes cn_dicts must be downloaded yourself, rime-ice is GPL and its files are not bundled in this repo; set translator/dictionary: my_keyboard in your schema and redeploy). For Shuxie itself, `tools/import_crawler_lexicon.py` converts the same crawler output (jin_lexicon.simp.dict.yaml / merged_lexicon.csv / lexicon_state.json) into the native lexicon format (joined pinyin / word / freq, ü→v, syllable-count and syllable-table validation, dedup-keep-max against the existing lexicon) and writes boost.tsv — no rime-ice word tables are imported. Shuxie is not Rime: it is this repo's own Kotlin pinyin engine (Lexicon.load in engine/Lexicon.kt merges assets lexicon.tsv+cedict.tsv+unihan.tsv+boost.tsv). This release stores the crawler zip's three seed entries (桂枝汤 is genuinely new; 长恨歌/阿胶 boost their correct readings) — the zip itself contained only the generator code and no output data file, so after a real crawl the same script imports the full result
- Note: debug test build, not yet verified on a real device (new entries' on-device candidate positions await retesting)

### [0.1.2.6] — 2027-01-02

- 新增（按参考视频）：九键与全键长按单个键，候选栏整行换成这一键自己的候选条，手指滑到哪一项哪项高亮、松手选哪一项——九键是「大写字母 + 本键数字 + 小写字母」（如 2 键 A B C 2 a b c），全键是「大写字母 + 键上角标（顶行数字、英文主行 @#$%'*& 与左括号、德语变音字母）+ 小写字母」。没滑选松手取消、不误触原键功能，短按行为完全不变。九键选字母进当前正在组的那段拼音（点段编辑状态只改该段，前后段、锁定与长句尾巴原样保留；九键组字存数字码，字母按它在电话键上的数字进入该段）；选数字（或全键选角标）先把当前组字按原规则上屏再上那个数字/符号，不进数字串重新组字。全键双拼/五笔与日韩键盘不给长按滑选（各走各的码），符号面板原长按弹窗不变
- 新增：键盘皮肤可上传图片或视频做背景（App「键盘与皮肤」页与键盘内自定义皮肤面板同一入口）——图片选好即拷进应用私有目录设为背景并持久化，超过 20MB 或图片无法读取会明确提示失败原因、不假装生效；视频可拖滑杆按秒截取一段（最长 30 秒），预览循环播所截片段，保存后键盘背景静音循环播选中的那几秒（只保存原文件与起止秒数、循环区间播放不转码另存，设置里可看清起止秒），键盘隐藏时暂停、重新显示续播。图片/视频二选一、换新覆盖旧的存储并清理旧文件，页内有预览与「移除背景（回到纯色皮肤）」入口。实现走硬件解码表面、没有逐帧软件重绘、不抢音频焦点，图片后台采样解码，键盘调节与快速打字不因此重建背景；视频文件不在/解码失败回退纯色并提示。夜间模式不显示图片/视频背景（走墨黑纯色底，关夜间恢复）
- 说明：debug 测试构建，未经真机验证（长按滑选、点段编辑里滑选字母改段、图片/视频背景与截取循环均待真机复测）

### [0.1.2.5] — 2027-01-02

- 重做：笔画键盘按深色参考图改成与九键同骨架同高度的网格——左列高键 ，。？！，右列 删除/重输/回车（回车占两行），底行 符/123/空格（带 0·语音小字）/中英；中间笔画键按图位置：第一行 1一、2丨、3丿，第二行 4丶、5折（折笔形字形，不用注音符号字形）、6通配，第三行 7分词、8:、9;（8/9 为标点键，点按先选首选候选再上标点，与九键标点列一致）。键角小数字、主字居中大字；通配是真通配（任意一笔）、分词是真隔断（两段笔画分别查字再拼组合词），颜色走皮肤 token 不写死深色
- 新增：拼音打字时点组字区的某一段拼音即可只改该段（九键与全键都可用）——点段进入编辑，打字/退格只改这一段的字母或数字，前面已锁/已选的段和后面未打完的拼音原样保留；选词上屏、点左列选音节、切走时退出该段编辑；只有一段时点选不替换首字，与正常续打一致
- 新增：外文（英文/德文）键盘在底行逗号键正上方加「拼写」键（小字标开/关），长按切换拼写模式（点按只提示不误触），开 = 打字母出拼写候选/补全点选上屏，关 = 字母直接上屏不出候选，选择持久保存；第三行字母略缩宽，整行总权与高度不变。英文只有全键一种键盘，这个键在全键上
- 修复（长句视频复现）：长串（如 qing'xie'mo'shi）里点左列锁 pin 后，尾巴数字（494366744）没有任何候选能拼上、看起来拼音被破坏——根因是锁定候选只接受「整词拼音以锁定音节开头」的词，尾巴只能靠整词匹配。现在锁定段组合与尾巴自身候选拼接，尾巴原样保留并继续组字；锁定与分词隔断并存时锁定优先（旧路径会把锁定丢掉从头重解尾巴）；点段编辑旧逻辑在段内打字时把全部锁定与隔断一并清空——改为只解除与编辑段重叠的锁定、隔断按长度差平移，段后内容不动；九键段内追加曾把段的显示拼音拼进数字串（点选后先退格再打字时候选全灭）——改为按 composing 里该段当前数字追加；全键分词隔断 xi'an 的段区间错位（隔断算进前一段长度）——映射时跳过字面隔断
- 修复：左列拼音列——删掉「全部」项（开头显示的本来就是全部匹配，不留假切换；解除锁定改为点已锁的最后一个音节再点一次，逐个解除，或退格进锁定段自动解除重叠部分）；显示顺序按音节字母长度从长到短（最长在最上面、单字母排最下，如 a/o/e），同长度按词频、再字母序，不按已打位数重排；滚动恢复改为按锁定内容判定，同内容续打原样恢复滚动（含顶部 0 位），只有用户点选/解除改变锁定时才滚到当前音节。左列点选同时校验音节码与当前数字对得上，对不上的旧列项点了不生效；中段选拼音只作用于当前段，后面的拼音与候选原样保留（回归测试断言无全部项、长度降序、单字母在末、长句尾巴不变）
- 说明：debug 测试构建，未经真机验证（笔画新布局、点段修改、拼写模式、长句尾巴均待真机复测）

### [0.1.2.4] — 2027-01-02

- 修复（真机复测反馈逐项核）：手写选字后本就清板，但切走再回来、空格/回车后笔迹残留——现选字上屏、切走切回新输入框、空格、回车都自动清空书写板（多笔连写中途不清空），手写板上「⌫」先清没选的笔迹、清完再退宿主文字，手动「清空」保留
- 修复：双拼 luo 型音节打不出（罗/洛/落等）——解码旧逻辑按合法音节表第一个能成的韵母选，l+o 被 lo 截胡。改为先按声母定多音韵母（小鹤规则）、定不下来才用音节表兜底；另补 mm→m、nn→n、hm、hn 两键码。ng 与 neng 同码冲突，保留给 neng（固有限制）
- 修复：五笔打到一半（如 gg 等「一」全码 ggll）候选按编码字母序排、常用字沉底——前缀补全改为按词表频率序。码表本身经上游 Rime wubi86 与多份独立数据集逐项核对无误（的 rqy、中 khk、国 lgyi、我 trnt、们 wun、来 goi、中国 khlg 等标准 86 码；不是教程里流传的 rqyg/qntv 等口诀码）
- 修复：笔画键盘——新增「通配」键（任意一笔）。笔画序仍由字形中位线几何分类生成、个别字有判错，查询改为频率加权模糊排序：常用字错一两笔也能排到生僻精确匹配前面，不再错一笔就找不见
- 修复：九键打字时左侧拼音列乱跳——音节排序去掉「恰好用完数字置顶」这类随输入长度变化的规则，只按音节长度、词频、字母序排，相对顺序恒定（变长只过滤不改序）；左列滚动位置在续打重建时原样恢复，锁定音节变化时才按当前音节滚动
- 修复：切换符号/英文/九键/全键时键盘跳高——全键去掉单独数字行（数字改长按字母键，「符」键长按开数字键盘页），符号页改为整类可滚动网格（去掉分页条），三者总高与九键完全一致，高度缩放统一作用；笔画（3 行）与手写按各自设计高度不变
- 新增：成对符号自动补全——打（「《【〈〔〖『【"' 等左半边自动补上右半边、光标居中，再打右半边跳过不重复，空对子中间退格一次删一对；ASCII 直引号在字母数字相邻时不补（don't 照常）。覆盖符号面板现有成对符号
- 说明：debug 测试构建，未经真机验证；五笔约 9 万条非全量码表、双拼仅小鹤一方案、笔画只覆盖表内约 4000 字、手写约 1500 字模板（其余限制同 0.1.2.3）

### [0.1.2.3] — 2027-01-02

- 新增：键盘选择里的五种键盘全部接真实现，不再是「即将推出」占位卡——双拼（小鹤方案，每音节两键，解码后走现有拼音词库，选词后剩余拼音自动反编码续打）、笔画键盘（横竖撇捺折五键按笔顺输入，笔画序查表、错一笔也能模糊出字）、五笔键盘（86 版码表 9 万条，精确编码优先、前缀补全、z 为万能键）、半屏手写与全屏手写（书写板模板匹配识别，内置词库最常用约 1500 个单字模板，点选即上屏；全屏为输入法窗口内最大书写区）切换都在工具栏键盘选择面板
- 修复：展开全部候选面板标题被省略号截断（「全部候选 · 长按置顶/…」）、标题行下方空距过大——标题缩短为「全部候选（长按菜单）」，过长面板标题自动降一号字，分区标签去掉字体内边距并收紧上下边距；语言面板分组标签同类字体内边距空距一并修
- 改版：App 本体界面由挤成一页的长列表改六页分页（底部页签切换）——概览（启用引导+试打框）、键盘与皮肤（夜间模式/预设皮肤/自定义四色，与键盘工具箱是同一份设置）、输入设置（繁体/音效/振动/无痕/按应用记语言/模糊音）、词库（常用语+个人词库）、备份恢复（导入导出+隐私与数据清理）、关于（帮助+版本号）；全部原入口保留，SharedPreferences 键名不变，切页签不丢设置，增删操作后停留在原页
- 修复（假功能审计后）：工具栏定制里的「语言」开关是假的（面板能勾能存，工具栏却永远把它过滤掉）——摘除该开关，语言切换留在键盘底行中/英键（点切/长按面板照常）；备份的固定剪贴板只导出不恢复——导入时真正恢复为固定项；九键「重输」后残留的段编辑状态未清（可能影响紧接着的打字）——重输时一并清掉
- 说明：debug 测试构建，未经真机验证。手写模板与笔画序由公开字形中位线数据生成（makemeahanzi，源字体 Arphic 楷体），只覆盖常用字，生僻字手写可能认不出；五笔码表源自 Rime wubi86，许可与署名见 docs/DATA_SOURCES.md

### [0.1.2.2] — 2027-01-02

- 修复：真机截图里键盘调节面板底部提示行小字被切掉一半——该行固定 20dp 高且带字体内边距，系统字体放大后文字行高超过固定高，溢出部分被卡片下缘裁掉。现提示行改为最小高度、按文字实际高生长并去掉字体内边距；标题行与三个滑杆行的标签、数值同类问题一并修
- 修复：全输入法穷举同类截断（固定高容器装放大字）——候选栏拼音段/候选/空态提示、工具栏文字胶囊、九键左列音节与数字键盘标点列、符号页签与分页条、常用语/剪贴板与表情页签、语言大按钮、键盘选择面板、全部候选面板、网格按钮的字号一律按容器高与系统字体缩放封顶，字再大也不被裁；键帽字号封顶同步计入系统字体缩放；按键气泡改按文字实测宽高定尺寸；左列音节另按列宽封顶，长音节不再横向溢出
- 修复：扩展面板标题行空距过大（真机截图三处：常用语/键盘选择/表情）——标题行大内边距叠字体内边距，系统字体放大后整行虚高，标题与下方内容之间空出一大截。现标题行去掉字体内边距、收紧上下内边距并竖直居中，语言面板分组标签与语音面板同类大空距一并收紧，所有面板密度对齐主键盘
- 新增：自定义皮肤（工具箱 → 自定义皮肤）——键盘背景、按键底色、按键文字、强调色各一排色板，点选即存盘生效，可恢复默认配色；工具箱「皮肤」项在自定义生效时显示「自定义」，开夜间时优先夜间、关夜间恢复自定义，切换预设皮肤不清空自定义；自定义配色随备份导出/恢复，设置页跟随当前皮肤/夜间/自定义取色
- 说明：debug 测试构建，未经真机验证

### [0.1.2.1] — 2027-01-02

- 修复：键盘调节掉帧、灵敏度不够——滑杆每个进度事件都整块重建预览键盘（四五十个键全量新建）还连带重建候选栏，主线程被堵住，滑杆跟手延迟。现抬高只改边距立刻生效，高度/字体预览合并到下一帧只重建一次，只改抬高不重建、只改高度不重建候选栏；策略抽到 AdjustLogic 并加单元测试
- 修复：打字掉帧——每按一键候选栏新建最多 80 个词条并重算组字显示，按键气泡每次新建窗口，粗体字体每次重新合成，振动/音效服务每次重新查找。现组字显示只算一次、候选词条按位置复用旧控件、气泡窗口与内容复用只更新文字和位置、粗体与服务查找结果缓存
- 说明：debug 测试构建，未经真机验证

### [0.1.2.1] — 2027-01-02

- Fixed: keyboard-adjustment frame drops and poor slider response — every slider progress event rebuilt the whole preview keyboard (dozens of keys created from scratch) plus the candidate bar, blocking the main thread so the slider lagged behind the finger. Raise now applies via padding immediately; height/font previews are coalesced to one rebuild per frame, raise-only changes skip the rebuild, and height-only changes skip the candidate bar (policy extracted to AdjustLogic with unit tests)
- Fixed: typing frame drops — each keystroke recreated up to 80 candidate views and recomputed the composing display, created a new popup window for the key bubble, re-synthesized the bold typeface, and looked up system services anew. The composing display is now computed once, candidate views are pooled by position, the bubble window/content are reused with updated text and position, and bold typeface/service lookups are cached
- Note: debug test build, not yet verified on a real device

### [0.1.2.0] — 2027-01-02

- 修复：锁音节与分词路径漏单字——锁音节后旧实现只留前 12 个单字再截断，探针核实漏 31522/50032 条单字（竖等中低频字单独打不出来）。现普通/锁定/分词三条路径一致补齐首音节单字，审计门禁新增全量单字覆盖检查（50357 条单字在全键、九键、锁定路径均漏 0）
- 改进：左侧拼音列排序——恰好用完已打数字的完整音节排最前，其次较短完整音节按词频，单字母声母最后；打字过程中顺序不再跳来跳去
- 修复：语音输入——点完成后临时文字与最终结果重复上屏、识别服务挂死卡在正在听、出错后复用识别器假死、切输入框进错框。现停录等最终结果只上屏一次，新增超时看门狗，出错即销毁重建，网络类错误自动改在线重试，失焦作废在途会话
- 说明：debug 测试构建，未经真机验证

### [0.1.2.0] — 2027-01-02

- Fixed: locked-syllable and segmented paths dropped single characters — after locking a syllable only the first 12 singles survived truncation (probe: 31522/50032 singles missing, e.g. 竖 unreachable alone). All three paths (plain/locked/segmented) now backfill first-syllable singles; the audit gate gained full single-character coverage checks (50357 singles, 0 missing on full-key, 9-key and locked paths)
- Improved: left syllable column ordering — syllables that exactly consume the typed digits rank first, then shorter full syllables by frequency, initials last; order stays stable while typing
- Fixed: voice input — interim text and the final result each committed (duplicated text), a hung recognizer stuck on listening, a faulted recognizer reused into a fake-dead state, results landing in the wrong field after switching inputs. Stopping now waits for the final result and commits once, with a timeout watchdog, rebuild-after-error, online retry on network errors, and stale-session invalidation on focus loss
- Note: debug test build, not yet verified on a real device

### [0.1.1.9] — 2027-01-02

- 重做：符号键盘改四乘四网格（4 列 x 4 行，每页 16 个大键，六分类类内分页 16/16/8，上一页/下一页），底行返回/空格/删除/回车四等分
- 修复：长串组字候选与拼音无关（cheng'qi'fen'd 候选全是比/别/此/被）——根因是九键短前缀单字（24->比/此）分数压过整句候选。分段单字只按可能的第一个音节长度出，分数随剩余位数衰减；全键分段候选同理。审计门禁加候选相关性检查
- 修复：拼音行分隔符像逗号——弯引号 ’ 在内置字体里贴下渲染，改直引号 '（cheng'si'fen'd）
- 说明：debug 测试构建，未经真机验证

### [0.1.1.9] — 2027-01-02

- Redone: symbol keyboard is now a 4x4 grid (4 columns x 4 rows, 16 large keys per page, six categories paged 16/16/8 with prev/next), bottom row back/space/delete/enter in equal quarters
- Fixed: long composing strings showed candidates unrelated to the pinyin (cheng'qi'fen'd offered bi/bie/ci/bei characters) — short-prefix 9-key singles outscored sentence candidates. Segment singles now follow plausible first-syllable lengths and decay with remaining digits; full-key segment candidates likewise. Audit gate gained a candidate-relevance check
- Fixed: pinyin-row separator looked like a comma — the curly quote rendered low in the bundled font; now a straight apostrophe (cheng'si'fen'd)
- Note: debug test build, not yet verified on a real device

### [0.1.1.8] — 2027-01-02

- 修复：九键字母消失（键帽只剩小数字、空格主字没了）——根因是双行键用单个 TextView 两行文字，恢复字体内边距后第二行被顶出键帽。改为上下两个独立文字行（小字行+主字行）整组在键帽正中间，主字字号设下限，字母/符号/汉字/数字无论高度字体怎么调都居中完整可见不贴边不裁切；全键/数字/符号键盘同查
- 改进：键盘调节滑杆移进键盘区内悬浮（148dp），键盘外额外占高为 0，不占上方空间不把键盘顶下去，键盘本体实时预览
- 重做：符号键盘整版重做——常用/中文/英文/数学/货币/特殊六分类页签，每类 40 个均匀网格居中不裁切，常用标点一键可达，长按变体，返回/空格/删除/回车底行完整
- 说明：debug 测试构建，未经真机验证

### [0.1.1.8] — 2027-01-02

- Fixed: 9-key letters vanished (key caps showed only small digits, space main label gone) — two-line keys used one TextView with two text lines, and restored font padding pushed the second line out of the cap. Now two independent text rows (hint row + main row) centered as a group in the cap, with a main-label size floor; letters/symbols/characters/digits stay centered and fully visible at any height/font setting; full/numeric/symbol keyboards checked the same way
- Improved: keyboard-adjustment sliders now float inside the keyboard area (148dp) with zero extra height outside it — no space taken above the keyboard, live preview on the keyboard itself
- Redone: symbol keyboard rebuilt with six category tabs (Common/Chinese/English/Math/Currency/Special), 40 symbols each in a uniform centered grid, common punctuation one tap away, long-press variants, full back/space/delete/enter bottom row
- Note: debug test build, not yet verified on a real device

### [0.1.1.7] — 2027-01-02

- 修复：音节锁定等于没锁——锁定 lang/tao/jin 后无整词时旧实现回退未过滤候选（还是看还仅）。改为按锁定音节逐段组合（浪涛尽/郎陶进），锁定后候选一律与锁定音节对应，绝不回退
- 修复：拼音差一位字不对——in/ing、en/eng、an/ang 尾音节近似容错（不依赖模糊音开关），九键末音节少打一位也召回整句；kan huan jin 与 kan huan jing 前列均含看环境
- 修复：九键键帽字母底部裁切（ABC 下半截被切、JKL 成 IKI）——恢复字体内边距，字号按键高封顶（字体放大/键盘调矮自动降档），空格键小字缩短为「0·语音」不换行
- 修复：候选只有词组没单字/数量太少有重复——单字保底（前 12 至少 3 个单字）、展开面板词组/单字分区、锁定 bi/ci 与 zhu/zhen 候选充足（逐真首选）；审计门禁加候选数量/重复率/单字存在率检查
- 改进：键盘调节改紧凑小面板（标题 36dp + 三行滑杆各 36dp + 提示行 22dp = 166dp），只占键盘上方一小条，下方真键盘实时预览完整可见；文案无密码/锁定字样
- 说明：debug 测试构建，未经真机验证

### [0.1.1.6] — 2027-01-01

- 修复：九键组字显示数字串——拼音行与输入框组字改为显示拼音切分（23744 显示 ce'shi、9437446498633 显示 zhe'shi'ni'zuo'de），跟随首选候选实时更新、只截到已打位数，分段选字后剩余拼音同样显示拼音；已锁定音节与未锁定段视觉区分
- 修复：字体仍是手写体——根因是主题字体把系统 sans-serif 映射成艺术字体，指定 sans-serif 无效。改为内置 Noto Sans CJK SC 子集字体（SIL OFL 1.1，见 docs/fonts/），绕开系统字体映射，键帽/候选/设置页必然无衬线；子集外生僻字由系统字体回退
- 新增：键盘调节实时预览——高度/字体/抬高三条滑杆，调节面板下方保留真键盘，拖动立即变化，松手保存、取消恢复原值
- 改进：候选展开面板整齐替换键盘区（按词长打包成行、单行不叠字、高度与键盘对齐）；九键音节列等高、字号统一、少于 4 项时填满列高不留空白
- 改进：单字覆盖扩到 Unihan 有读音汉字——接入 Unicode Unihan 读音（kMandarin + kHanyuPinyin，Unicode 许可），单字覆盖 20925 → 41444 字，生僻字排序靠后、展开候选可达；字海 33 万为收录总量（含无读音/异体），拼音输入法覆盖的是有读音汉字，不吹 33 万
- 修复：候选质量整类问题——功能词组补齐（这是/做的/我的等）、整句切分每段单字选项扩到 6（抠等中频字不再被挤出）、虚词单字拼凑罚分（侧是/测是不进前列）、补全多余字与分段候选不压整句首选（这是你做的/别抠嘴首选）
- 新增：候选系统性审计门禁 `tools/audit_candidates.sh`——全部音节单字召回（全键+九键）、GB2312 一级常用字单打可达、词条召回抽样、候选无占位符、单字覆盖与生僻字抽样、实机原例回归；每版自检必跑，不过不打包
- 说明：debug 测试构建，未经真机验证

### [0.1.1.5] — 2027-01-01

- 设计：整套 UI 设计系统——设计令牌（颜色派生/圆角/间距/字号字重层级）统一键盘、候选栏、工具栏、各面板与设置页；默认系统无衬线字体（显式 sans-serif，不跟随设备手写字体）；图标统一线条矢量风格，不再用 emoji 当图标；首选/选中态改为克制的强调色文字加浅色底；键帽发丝描边与背景分层，空格键语音提示融入键面小字
- 改进：候选栏改两行式——上行组字拼音（可点选音节段）加工具箱/关闭键盘小图标，下行候选横滑加展开小图标；拼音显示与实际输入一一对应（切分只加分隔符、九键显示锁定音节加未锁定数字，不自动补全改写）；一行至少看得到 4 个单字候选
- 改进：符号键盘重做——统一 10 列网格、符号去重按类排列（中文标点/括号引号成对/常用/英文数学），底行与上方对齐；工具栏图标尺寸统一
- 修复：单字打不出来——单音节全部单字进展开候选（常用在前、生僻在后），单字可达率 61.4% → 约 100%（27485/27486，唯一例外是读音 xx 的「働」）；「生僻字」shengpizi/九键 743647494 首选，僻/龘/犇/淼/焱/垚/䶮 均可达；打词组候选含首音节单字，选字后剩余拼音继续组字
- 修复：九键音节筛选列可上下滚动，全部匹配音节可达（不再固定 4 个），选中态保持
- 说明：debug 测试构建，未经真机验证

### [0.1.1.4] — 2027-01-01

- 修复：拼音识别不全——根因是词条拼音按单字首选读音拼写，多音字词系统性错位（重庆只有 zhongqing、了解只有 lejie、音乐只有 yinle）。接入合法开放大词库 CC-CEDICT（CC BY-SA 4.0，125714 条，派生文件 cedict.tsv 单独隔离许可）与 phrase-pinyin-data（MIT）：补正确拼音 1652 条、新增词 58179 条、删读音错配 1458 条；词条 108356 → 167024。注：《新华字典/新华大词典/现代汉语词典》为商务印书馆等版权作品、无开源授权，不能抓取内置，故用开放词库替代（详见 docs/DATA_SOURCES.md）
- 修复：候选词太少又离谱（hai'zi'ni 只有孩子你/海鹰/海三个）——候选改为整词+整句多路径+分段词+首音节单字+补全多路召回，九键精确词加分下调；haizini 全键 16 个候选（孩子你/孩子/还/海…）、九键 38 个，海鹰出前十；申请信、行（xing/hang 双读音）等补词加权进前列
- 新增：下拉栏——候选栏右侧「展开∨」文字胶囊打开多行展开候选面板（可滚动、点选上屏、「收起∧」关闭）；组字时工具箱下拉入口保留在候选栏最左，不再被候选栏顶掉
- 改进：工具栏/候选栏右上角固定关闭键盘 ⌄（正常输入法惯例），语言切换只在键盘下边中/英键，右上角不再放语言胶囊；候选展开与关闭键盘外观分开、互不误触
- 新增：组字拼音可点选编辑——拼音按音节段显示（切分与首选候选读音对应，如西安 xi'an、申请信 shen'qing'xin），点某段选中后打字替换该段、退格删段内字母，九键全键都要，不必整串重打
- 新增：语音输入（路线图第二期提前）——长按空格（九键 0 空格/全键空格，键面带 🎤）或工具栏 🎤 触发系统 SpeechRecognizer，优先离线、跟随当前语言，录音面板有状态与取消/完成；新增 RECORD_AUDIO 权限，只在触发语音时申请
- 新增：表情扩到 1134 个、9 个分类（笑脸/手势/爱心/动物/食物/活动/物品/出行/颜文字）+ 最近使用，分类标签切换、网格滚动；Unicode 字符本身，无图片包
- 改进：ü 的 u 写法（nu/lu/nue/lue、u:）可打女/绿/虐/略；容错扩到打错/漏/多一位；简拼按字数切音节（xa 找西安）
- 改进：面板排版系统性整理——数字键盘按搜狗式 5 列网格重排（左符号列、1-9 九宫格、右删除/./回车跨行、底符/返回/0/空格）；工具箱图标+文字 4 列网格、更多设置 2 列整齐网格，文字不竖排断行；剪贴板分类标签（全部/网址/电话/邮箱/地址）+编辑入口，常用语与剪贴板并排；工具栏图标化；舒写设置页行高/间距/按钮统一，不重叠不错位
- 说明：debug 测试构建，未经真机验证；语音是否离线取决于设备识别服务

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

> Status: version 0.1.3.0 test build completed (debug APK, not released). Features in the Version 1 scope below are implemented and verified by unit tests and packaging; not yet verified on a real device. Roadmap items remain planned.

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

Included: Simplified Chinese pinyin full-key and 9-key, English full-key; sentence candidates, expandable candidate bar, long-press pin/demote/delete; fuzzy-pinyin toggles; initial-letter input and pinyin typo tolerance; personal lexicon with learning, deletion, and frequency decay; name/colloquial/professional lexicon strategy as a key acceptance item; importing Sogou lexicon and phrases from text; well-defined composing lifecycle; cursor gestures, number row, long-press symbols, Chinese punctuation. Basic in-typing switching among Chinese, English, German (QWERTZ, long-press ä/ö/ü/ß), Japanese (romaji to kana with basic kanji conversion), and Korean (Dubeolsik composition), remembered per app. Common phrases beside clipboard history with pinning, sensitive-content filtering, and auto-expiry; emoji entry beside phrases. Toolbox v1: quick translation (on-device ML Kit strip above the candidate bar; Chinese↔English, Chinese↔Japanese and Chinese↔Korean pairs selectable in a 选择语言 dialog, live re-translation into the host field as composition, 确认 commits and cleared for the next sentence), keyboard adjustment (height, font size), raise mode, key feedback, one-hand keyboard, night mode, Traditional Chinese toggle, built-in skins, customizable toolbar, help & feedback, and More Settings last. Fully offline core input; no learning in sensitive fields; incognito toggle; one-tap clearing of learned data; export/import backup; first-run enablement guide; basic TalkBack support and gesture-conflict handling.

Explicitly later: shuangpin, stroke, Wubi, handwriting, swipe typing, floating/game/mechanical keyboards, voice input, French/Spanish, Zhuyin/Cantonese schemes, downloadable language packs, RTL languages, and multi-device sync.

## 🗺 Roadmap

- **Phase 2:** shuangpin (Xiaohe, Ziranma, etc.), stroke input, half-screen handwriting, swipe and swipe-up input, floating keyboard, game keyboard, mechanical keyboard, voice input, custom backgrounds and layouts.
- **Phase 3:** Wubi, full-screen handwriting, Traditional Chinese schemes (Zhuyin, Cangjie, Cantonese pinyin), French, Spanish, and per-language localization acceptance.
- **Phase 4:** downloadable language packs with incremental updates and rollback, RTL/BiDi, foldable and tablet layouts, split keyboard, external keyboard mapping, autofill integration, Direct Boot fallback, optional encrypted sync.
- **Throughout:** lexicon license auditing, pseudo-localization testing, per-language minimum acceptance checklists, engine/language-pack compatibility matrix, local diagnostics export.

## 📲 Download & Installation

No formal release yet. 0.1.3.0 is a debug test build; an APK will be published in Releases after on-device verification. You can also build it locally as described below.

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

Verified against the actual code (0.1.3.0):

- **Permissions requested:** `VIBRATE` (key feedback, normal permission); `RECORD_AUDIO` (microphone, checked/requested only when the user long-presses space or taps the toolbar 🎤 for voice input; if denied, voice is unavailable and typing is unaffected); `INTERNET` (only to download an ML Kit on-device language model the first time a language pair is used in quick translation; core typing never uses the network).
- **Data processing:** core input, lexicon, and learning are local-only and fully offline. Voice input uses the Android system SpeechRecognizer service with offline preferred (EXTRA_PREFER_OFFLINE); whether it is truly offline depends on the device's recognition service and it may use the network — voice is not promised to be fully offline.
- **Data collection:** no analytics or advertising SDKs.
- **Local storage:** personal lexicon, phrases, clipboard history, and settings in the app-private directory.
- **Data deletion:** in-app controls to clear learned data, clipboard history, and all local data.
- **Privacy policy:** no standalone privacy policy page yet; to be added before release.

**Third-Party Services & Data Flow:** voice recognition is a device system service (see above); quick translation uses Google's ML Kit on-device engine — translations are produced on the device and text is not sent to a third-party translation service, but each language pair needs a one-time online download of its language model from Google servers (offline afterwards; on devices without Google Play services, or for pairs with no on-device model, the download fails and the panel says so explicitly).

## ⌨️ Gestures / Shortcuts

| Trigger | Applies to | Function |
|---------|---------|------|
| Swipe on space bar | While typing | Move cursor |
| Long-press and slide | 9-key / full keyboard | That key's own options appear (9-key ABC/digit/abc, full-key letter/corner/lowercase); release on an item to pick it; taps unchanged |
| Double-tap space | End of sentence | Insert period (can be disabled) |

## 🛠 Tech Stack

Native Android (Kotlin 2.0.21), InputMethodService, programmatic Views (no Compose; AndroidX enabled only for ML Kit). Custom DP-segmentation pinyin engine with an offline lexicon; data sources and licenses in [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md). Build: Gradle 8.9 + Android Gradle Plugin 8.7.3, compileSdk/targetSdk 35, minSdk 35.

## 💻 Local Development

Requirements: JDK 17, Android SDK 35 (platform and build-tools).

```bash
./gradlew assembleDebug        # Build the debug APK
./gradlew testDebugUnitTest    # Run unit tests
```

Where the Gradle daemon cannot communicate, use the manual script: set `JAVA_HOME`, `ANDROID_HOME`, and `KOTLINC_HOME`, then run `./tools/build-manual.sh`.

Before every release, run the candidate audit gate (`./tools/audit_candidates.sh` with `JAVA_HOME` and `KOTLINC_HOME` set); do not package if it fails.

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

Versioning: four-part version numbers (e.g. 0.1.1.1); each part carries at 10 (the version after 0.1.2.9 is 0.1.3.0).

### [0.1.2.8] — 2027-01-02

- Corrected: spelling-mode placement — the standalone 拼写 key in the third letter row of the foreign keyboards is removed (letters return to full width), and spelling mode now shares the comma key: on English/German the bottom-row comma key taps as a normal comma and long-presses to toggle spelling on/off, with a small 拼写开/拼写关 state label on the key and a Toast confirming the state; any in-progress foreign composition is committed verbatim first so no characters are lost. Double-pinyin/Wubi/Japanese/Korean are unchanged. Regression tests cover the long-press toggle truth table and key label, compose-vs-direct-commit behaviour per state, and segment editing / long-sentence tails staying intact
- New: the crawler actually ran — 50 Chinese Wikipedia articles (seeds in tools/crawler/seeds_zh_wiki.txt) crawled by lexicon_suite (built-in robots/rate-limit/same-scope/size caps), segmented with jieba plus PMI/entropy new-word discovery (6896 simplified entries), then strictly post-filtered (already-in-lexicon words, outside length 2–6, edge function characters, raw hits < 5, and polyphonic words whose readings no phrase dictionary confirms are all dropped) down to 402 genuinely new words imported into boost.tsv; rime/jin_lexicon.simp.dict.yaml is updated to the filtered import set, and the crawler source (with an OpenCC config-name compatibility fix), seeds and filter script are archived in tools/crawler/
- Evaluated, not imported: neither jieba's dictionary nor THUOCL carries pinyin, so counts were computed under a strict rule (every character unambiguous, or phrase-dictionary-confirmed: jieba 80388+14770, THUOCL 32390) — but the safe subsets are mostly low-frequency long-tail words and THUOCL's licence wording is ambiguous, so this release bulk-imports neither and only records the evaluation (see docs/DATA_SOURCES.md and tools/crawler/README.md). Shuxie stays on its own Kotlin pinyin engine; no librime migration
- Note: debug test build, not yet verified on a real device (long-press-comma spelling toggle and new-word candidate positions await on-device retesting)

### [0.1.2.6] — 2027-01-02

- New (per the reference video): long-pressing a single key on the 9-key and full keyboards swaps the candidate bar for that key's own options strip — slide your finger to an item and release to pick it. 9-key: uppercase letters, this key's digit, lowercase letters (e.g. key 2: A B C 2 a b c); full keyboard: uppercase letter, the key's corner label (top-row digits, English home-row @#$%'*& and left bracket, German accented letters), lowercase letter. Releasing without choosing cancels without triggering the key; taps are unchanged. A 9-key letter joins the segment being composed (in tap-segment edit mode only that segment changes; earlier/later segments, locks and long-sentence tails are preserved — 9-key composing stores digit codes, so a letter enters its segment as that key's digit); picking a digit (or a full-key corner label) commits the current composition first, then the digit/symbol itself, never re-interpreted as a digit string. Chinese double-pinyin/Wubi and Japanese/Korean keyboards get no long-press slide (their own codes); the symbol panel's long-press dialog is unchanged
- New: keyboard skins can use an uploaded image or video as background (same entry on the app's Keyboard & Skin page and in the in-keyboard custom skin panel). An image is copied into app-private storage, persisted, and shown full-bleed; files over 20MB or unreadable images fail with a clear message instead of pretending to work. A video can be trimmed by second-level sliders to a segment of at most 30 seconds, previewed looping, and then saved: the keyboard background plays that segment muted and looping (the original file plus start/end seconds are stored — range looping, no transcoded copy), pausing when the keyboard hides and resuming when it shows again. Image and video are mutually exclusive, replacing cleans up the old files, and the page offers previews and a "remove background (back to the solid-color skin)" entry. Playback uses a hardware-decoded surface with no per-frame software redraw and no audio focus; images are sampled on a background thread; keyboard adjustment and fast typing do not restart the background. Missing files or decode failures fall back to the solid skin with a notice. Night mode hides image/video backgrounds (solid black base; turning it off restores them)
- Note: debug test build, not yet verified on a real device (long-press slide selection, letter picks inside segment editing, and image/video backgrounds with trimming all await on-device testing)

### [0.1.2.5] — 2027-01-02

- Redone: the Stroke keyboard now follows the dark reference layout with the same skeleton and height as the nine-key grid — tall left column ，。？！, right column 删除/重输/回车 (Enter spans two rows), bottom row 符/123/空格 (with the 0·语音 hint)/中英. Stroke keys sit where the reference puts them: row 1 = 1一、2丨、3丿， row 2 = 4丶、5折 (fold-stroke glyph, not a zhuyin-shaped character), 6通配， row 3 = 7分词、8:、9; (8/9 are punctuation keys — tap picks the top candidate first, then the punctuation, matching the nine-key punctuation column). Small corner numbers, big centered glyphs; 通配 is a real any-stroke wildcard and 分词 a real separator (the two stroke segments are looked up separately and combined). Colors come from the skin tokens, not hardcoded dark
- Added: while composing pinyin, tap any segment in the composing row to edit only that segment (nine-key and full-key) — typing/backspacing changes just that segment's letters or digits; locked/previously picked segments before it and unfinished pinyin after it stay untouched. Picking a candidate, tapping the left syllable column, or switching away exits segment editing; with a single segment the first key appends instead of replacing, same as normal typing
- Added: the foreign (English/German) keyboard gets a 拼写 key directly above the bottom-row comma key (small 开/关 state label); long-press toggles spelling mode (a tap only shows a hint, so it can't be triggered by accident) — on = letters compose and offer spelling candidates/completions to pick, off = letters commit directly with no candidates. The choice persists; the third letter row narrows slightly so the row total and keyboard height are unchanged. English has only the full keyboard, so the key lives there
- Fixed (reproduced from the long-sentence video): in a long string (e.g. qing'xie'mo'shi) locking pin in the left column left the tail digits (494366744) with no candidate able to attach, so the tail pinyin looked destroyed — locked candidates only accepted whole words starting with the locked syllable. Locked-segment combinations now join with the tail's own candidates, so the tail survives and keeps composing; when a lock and a 分词 separator coexist the lock wins (the old path discarded the lock and re-parsed the tail from scratch); segment editing used to clear ALL locks and separators on the first typed character — now only locks overlapping the edited segment are dropped and separators shift by the length delta, leaving everything after the segment untouched; nine-key segment appending once spliced the segment's display pinyin into the digit string (tap a segment, backspace, then type and candidates vanished) — appending now uses the segment's current digits from composing; full-key segment ranges for xi'an were shifted by the literal separator — mapping now skips it
- Fixed: the left syllable column — the 全部 (All) item is removed (the column already shows every match from the start, so no fake switch; unlock by tapping the last locked syllable once more to drop locks one by one, or backspace into a locked segment to release the overlap). Display order is by syllable letter length, longest first, single letters (a/o/e…) last; same length falls back to frequency, then alphabetical — never re-sorted by how many digits are typed. Scroll restore is now keyed on the lock CONTENT: same locks restore the scroll position verbatim (including 0 at the top), and auto-scroll to the current syllable happens only when the user actually changes the lock. Left-column taps are validated against the current digits; stale items do nothing, and picking a syllable mid-sentence only affects the current segment while the following pinyin and candidates stay intact (regression tests assert: no 全部 item, length-descending order, single letters last, long-sentence tail unchanged)
- Note: debug test build, not yet verified on a real device (new stroke layout, tap-segment editing, spelling mode, and long-sentence tails all await on-device retesting)

### [0.1.2.4] — 2027-01-02

- Fixed (item by item from on-device feedback): handwriting already cleared after picking a character, but strokes survived leaving and returning, and after Space/Enter — the pad now also auto-clears on a new input field and after Space/Enter (never mid multi-stroke character); on the handwriting pad ⌫ first clears unpicked strokes, then deletes host text; the manual Clear key stays
- Fixed: Shuangpin syllables like luo (罗/洛/落） were untypable — decoding picked the first table-valid final, so l+o was stolen by lo. Decoding now decides multi-candidate finals by initial first (Xiaohe rule) and only falls back to the syllable table; mm/nn/hm/hn zero-initial codes added. ng and neng share one code; it stays with neng (inherent limit)
- Fixed: mid-code Wubi completions (e.g. gg on the way to 一 ggll) were ordered by code alphabetically, burying common characters — prefix completions now follow table (frequency) order. The table itself was verified entry-by-entry against upstream Rime wubi86 and several independent datasets （的 rqy, 中 khk, 国 lgyi, 我 trnt, 们 wun, 来 goi, 中国 khlg are the standard 86 codes; tutorial mnemonic codes like rqyg/qntv are not)
- Fixed: Stroke keyboard gains a real wildcard key (any stroke). Stroke sequences still come from geometric classification of character medians and can still be wrong for individual characters, so lookup is now frequency-weighted fuzzy ranking — a common character with one or two stroke errors ranks ahead of obscure exact matches instead of vanishing from the candidate list
- Fixed: the nine-key left syllable column jumped around while typing — syllable ordering no longer depends on how many digits are typed (length, then frequency, then alphabetical; relative order never changes, longer input only filters), and the column's scroll position is preserved across rebuilds within the same lock state
- Fixed: switching to Symbols/English/nine-key/full-key changed the keyboard height — full keyboards drop their separate number row (digits move to letter long-press; long-press 符 opens the numeric page), and the symbol page becomes one scrollable grid for the whole category (pager removed). All three now match the nine-key height exactly at every height scale; Stroke (3 rows) and handwriting keep their designed heights
- Added: paired-symbol auto-completion — typing a left bracket/quote/book-title mark inserts its partner with the cursor in the middle, typing the right half skips over it instead of duplicating, and backspacing inside an empty pair deletes both. ASCII straight quotes don't pair next to letters/digits (don't stays intact). Covers every paired symbol in the symbol panel
- Note: debug test build, not yet verified on a real device. Limits unchanged from 0.1.2.3: Wubi ~90k entries not a full rare-character table, Shuangpin is the Xiaohe scheme only, Stroke covers ~4,000 characters, handwriting ~1,500 templates

### [0.1.2.3] — 2027-01-02

- Added: the five keyboards in the keyboard-choice panel are now real instead of "coming soon" placeholders — Shuangpin (Xiaohe scheme, two keys per syllable, decoded into the existing pinyin lexicon; after picking a word the remaining pinyin re-encodes back to double-pinyin codes), Stroke keyboard (five stroke keys 横竖撇捺折 typed in stroke order, fuzzy rank-ordered lookup), Wubi keyboard (86 code table, 90k entries, exact codes first with prefix completion, z as wildcard), half-screen and full-screen handwriting (a writing pad with template-matching recognition over ~1500 of the most common single characters, tap a result to commit; full-screen means the largest writing area inside the IME window)
- Fixed: the expanded candidate panel's title was ellipsized ("全部候选 · 长按置顶/…") with an oversized gap under the title row — the title is shortened, long panel titles drop one text size step, and section labels lose their font padding with tighter vertical padding; the same font-padding gap in the language panel's section labels is fixed too
- Redesigned: the app's settings screen is now six bottom-tab pages instead of one long scrolling list — Overview (enable guide + try-typing box), Keyboard & Skin (night mode, preset skins, custom colors — the same settings as the in-keyboard toolbox custom skin), Input Settings (traditional output, sound, vibration, incognito, per-app language memory, fuzzy pinyin), Lexicon (phrases + personal words), Backup & Restore (import/export + privacy/clear actions), About (help + version). Every previous entry point is preserved, preference keys are unchanged, and add/delete actions keep you on the current page
- Fixed (from the fake-feature audit): the toolbar-customization "Language" toggle was a dead switch (it could be ticked and saved but was always filtered out of the toolbar) — the toggle is removed and language switching stays on the bottom-row 中/EN key; pinned clipboard items were exported in backups but never restored — import now restores them as pinned; the nine-key "重输" clear left stale segment-edit state behind — it now clears it too
- Note: debug test build, not yet verified on a real device. Handwriting templates and stroke sequences are generated from public character median-stroke data (makemeahanzi, Arphic Kai fonts) and cover common characters only; obscure characters may not be recognized by handwriting. The Wubi code table comes from Rime wubi86 — see docs/DATA_SOURCES.md for licensing

### [0.1.2.2] — 2027-01-02

- Fixed: a real-device screenshot showed the hint line at the bottom of the keyboard-adjustment panel clipped in half — the row was a fixed 20dp tall with font padding included, so when the system font scale grew, the text line exceeded the row and the overflow was cut off by the card's bottom edge. The hint row now uses a minimum height that grows with the actual text height and drops font padding; the same issue in the title row and the three slider rows' labels/values is fixed too
- Fixed: audited the whole IME for the same clipping class (enlarged text inside fixed-height containers) — candidate-bar pinyin segments/candidates/empty hint, toolbar text pills, the nine-key left syllable column and numeric-keypad punctuation column, symbol tabs and pager, phrase/clipboard and emoji tabs, language big buttons, the keyboard-choice panel, the all-candidates panel, and grid buttons now cap text size by container height and system font scale so text is never clipped at any size; key-cap text caps now include the system font scale; the key bubble sizes itself from measured text; left-column syllables are additionally capped by column width so long syllables never overflow horizontally
- Fixed: oversized gaps in expanded panels (three real-device screenshots: phrases, keyboard choice, emoji) — the panel title row stacked large fixed padding on top of font padding, so at enlarged system font scales the row ballooned and left a big empty gap between the title/tool row and the content below. The title row now drops font padding, tightens vertical padding, and centers vertically; the same oversized gaps in the language panel's section labels and the voice panel are tightened too, aligning every panel's density with the main keyboard
- Added: custom skin (Toolbox → Custom skin) — swatch rows for keyboard background, key background, key text, and accent; tapping a swatch saves and applies immediately, with a restore-default action. The Toolbox skin item shows "Custom" while overrides are active; night mode takes precedence while on and custom colors return when it is off; switching preset skins does not clear custom colors. Custom colors ride along in backup export/restore, and the settings page now follows the current skin/night/custom colors
- Note: debug test build, not yet verified on a real device

### [0.1.1.7] — 2027-01-02

- Fixed: syllable locking did nothing — with lang/tao/jin locked and no whole word, the old code fell back to unfiltered candidates. Now candidates are composed segment-by-segment from the locked syllables （浪涛尽/郎陶进） and always match the lock, never falling back
- Fixed: one-letter-off pinyin gave wrong characters — near-tail tolerance for in/ing, en/eng, an/ang (independent of fuzzy toggles), and 9-key last-syllable one-digit-short sentence recall; both kan huan jin and kan huan jing rank 看环境 at the front
- Fixed: 9-key key-cap letters clipped at the bottom (ABC cut, JKL looked like IKI) — font padding restored, type size capped by key height (auto-steps down when font is enlarged or keyboard shortened), space-key hint shortened to "0·语音" so it never wraps
- Fixed: candidates were phrases only, too few, with duplicates — single characters guaranteed (at least 3 in the first 12), expanded panel split into phrase/single sections, locked bi/ci and zhu/zhen yield plentiful candidates （逐真 first); audit gate now checks candidate count, duplicates, and single-character presence
- Improved: keyboard adjustment is now a compact strip panel (36dp title + three 36dp slider rows + 22dp hint row = 166dp) above the keyboard, with the real keyboard fully visible for live preview; no password/lock wording anywhere
- Note: debug test build, not yet verified on a real device

### [0.1.1.6] — 2027-01-01

- Fixed: 9-key composing showed the digit string — the pinyin row and in-editor composing text now show segmented pinyin (23744 shows ce'shi, 9437446498633 shows zhe'shi'ni'zuo'de), following the top candidate in real time and truncated to the digits typed; remaining pinyin after segment picking also shows as pinyin; locked syllables are visually distinct
- Fixed: handwriting font persisted — theme fonts remap system sans-serif to artistic fonts, so specifying sans-serif did nothing. Now bundles a Noto Sans CJK SC subset (SIL OFL 1.1, see docs/fonts/), bypassing system font mapping so keys/candidates/settings are always sans-serif; characters outside the subset fall back to system fonts
- Added: real-time keyboard adjustment preview — height/font/raise sliders with the real keyboard visible below the panel; dragging applies immediately, releasing saves, cancel restores original values
- Improved: expanded candidate panel cleanly replaces the keyboard area (rows packed by word length, single-line, height aligned with the keyboard); 9-key syllable column items are equal-height with uniform type size and fill the column when fewer than 4
- Improved: single-character coverage extended to all Unihan characters with Mandarin readings (kMandarin + kHanyuPinyin, Unicode license): 20,925 → 41,444 characters, rare characters ranked later and reachable in expanded candidates. The 330k figure for Zihai is total collected glyphs including unread/variant forms; a pinyin IME covers characters with readings, so no 330k claim
- Fixed: candidate-quality classes — missing function phrases added （这是/做的/我的 etc.), sentence segmentation keeps 6 single-character options per segment （抠 no longer squeezed out), function-character junk penalized （侧是/测是 out of the front), completions and segment candidates no longer outrank whole-sentence top candidates （这是你做的/别抠嘴 first)
- Added: systematic candidate audit gate `tools/audit_candidates.sh` — all-syllable single-character recall (full + 9-key), GB2312 level-1 common characters reachable, lexicon recall sampling, no placeholder candidates, single-character coverage and rare-character sampling, real-device regression cases; must pass every release before packaging
- Note: debug test build, not yet verified on a real device

### [0.1.1.5] — 2027-01-01

- Design: a real UI design system — design tokens (derived colors, radii, spacing, type scale) unify keyboard, candidate bar, toolbar, panels, and settings; explicit system sans-serif (no device handwriting font); consistent line-style vector icons instead of emoji icons; restrained accent-text-on-soft-tint selection states; hairline key borders; voice hint integrated into the space key
- Improved: two-row candidate bar — composing pinyin (tap a segment to edit) with toolbox/close icons on top, scrolling candidates with an expand icon below; pinyin display matches actual input exactly (segmentation only adds separators; 9-key shows locked syllables plus remaining digits, no auto-completion rewriting); at least 4 single-character candidates visible
- Improved: symbol keyboard rebuilt — uniform 10-column grid, deduplicated symbols grouped by type (Chinese punctuation, paired brackets/quotes, common, English/math), bottom row aligned; uniform toolbar icon sizes
- Fixed: single characters unreachable — all single characters for a syllable now appear in the expanded candidates (common first, rare later); single-character reachability 61.4% → ~100% (27485/27486; sole exception 働 read "xx"); 生僻字 is top candidate for shengpizi / 9-key 743647494; 僻/龘/犇/淼/焱/垚/䶮 all reachable; phrase typing includes first-syllable single-character options, remaining pinyin keeps composing after picking one
- Fixed: 9-key syllable filter column scrolls vertically; all matching syllables reachable (no fixed 4), selection state preserved
- Note: debug test build, not yet verified on a real device

### [0.1.1.4] — 2027-01-01

- Fixed: incomplete pinyin recognition — word pinyin had been generated from each character's first reading, so polyphonic words were systematically wrong （重庆 only zhongqing, 了解 only lejie, 音乐 only yinle). Integrated the legally open CC-CEDICT lexicon (CC BY-SA 4.0, 125,714 entries; derived file cedict.tsv kept under its own license) plus phrase-pinyin-data (MIT): 1,652 corrected readings, 58,179 added words, 1,458 wrong-reading entries removed; lexicon 108,356 → 167,024 entries. Note: Xinhua Dictionary / Modern Chinese Dictionary are copyrighted works with no open license and cannot be bundled, hence the open-lexicon substitute (see docs/DATA_SOURCES.md)
- Fixed: too few and irrelevant candidates (hai'zi'ni showed only 孩子你/海鹰/海) — candidates now combine exact words, multi-path sentence segmentation, segment words, first-syllable characters, and completions; 9-key exact-word bonus lowered. haizini now yields 16 candidates full-key and 38 on 9-key with relevant words first; 申请信 and 行 (both xing/hang) rank at the front
- Added: dropdowns — an "展开∨" pill at the candidate bar's right opens a scrollable multi-row candidate panel (tap to commit, "收起∧" to close); the toolbox dropdown stays at the candidate bar's far left while composing instead of being pushed away
- Improved: top-right of the toolbar/candidate bar is now the close-keyboard ⌄ button (standard IME convention); language switching lives only on the bottom Chinese/foreign key; expand and close are visually distinct
- Added: tap-to-edit composing pinyin — syllable segments match the top candidate's reading （西安 xi'an, 申请信 shen'qing'xin); tap a segment, then typing replaces it and backspace deletes within it, on both 9-key and full-key
- Added: voice input (brought forward from Phase 2) — long-press space (9-key 0-space / full-key space, 🎤 on the key) or the toolbar 🎤 starts the system SpeechRecognizer, offline-preferred and following the current language, with a listening panel (cancel/finish); new RECORD_AUDIO permission, requested only when voice is triggered
- Added: emoji expanded to 1,134 across 9 categories (smileys, gestures, hearts/symbols, animals/nature, food, activities, objects, travel, kaomoji) plus recents, with category tabs and scrolling grid; plain Unicode characters, no image pack
- Improved: ü typed as u (nu/lu/nue/lue, u:) reaches 女/绿/虐/略; typo tolerance covers one wrong/missing/extra letter; initials split by character count (xa finds 西安）
- Improved: systematic panel layout cleanup — numeric keyboard rearranged into a Sogou-style 5-column grid (left symbol column, 1-9 pad, right delete/./spanning enter, bottom symbol/back/0/space); toolbox is an icon+label 4-column grid and More Settings a tidy 2-column grid with no vertical text wrapping; clipboard category tabs (all/URL/phone/email/address) plus edit entry, phrases and clipboard side by side; icon toolbar; settings page row heights/spacing/buttons unified with no overlap
- Note: debug test build, not yet verified on a real device; voice offline behavior depends on the device recognition service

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
