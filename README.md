# 空叶文档 KongyeDocs

> [!IMPORTANT]
> **本项目仅供个人学习与交流使用，请勿用于任何商业用途。**
>
> 应用的界面外观与交互设计参考了「石墨文档」，「石墨文档」相关的名称、商标、界面设计及著作权均归其权利人所有，本项目与石墨文档官方无任何关联。
>
> **如有侵权，请通过 Issues 联系我，我会第一时间删除。**

空叶文档是一款用 Kotlin 和 Jetpack Compose 开发的原生 Android 笔记应用。无需注册，笔记默认保存在手机上。你可以用块编辑器整理文字、待办和表格，也可以通过 WebDAV 备份数据，在多台设备间同步文档和密码。

[下载最新版 APK](https://github.com/Mayleaves/KongyeDocs/releases/latest) · [软件截图](#软件截图) · [小猫动画](#小猫动画) · [更新日志](CHANGELOG.md)

## 软件截图

| 我的桌面 | 块编辑器 | 模板库 |
| :---: | :---: | :---: |
| [![以网格查看文件夹与笔记](docs/screenshots/desktop.png)](docs/screenshots/desktop.png) | [![用标题、待办和表格安排沿河散步](docs/screenshots/editor.png)](docs/screenshots/editor.png) | [![从会议纪要、读书笔记等模板创建文档](docs/screenshots/templates.png)](docs/screenshots/templates.png) |
| **最近打开** | **深色模式** | **我的 · 互动小猫** |
| [![置顶文档和最近打开的笔记](docs/screenshots/recent.png)](docs/screenshots/recent.png) | [![在深色模式下阅读散步计划](docs/screenshots/night.png)](docs/screenshots/night.png) | [![我的页面中扑逗猫棒的线条小猫](docs/screenshots/me-wand.png)](docs/screenshots/me-wand.png) |

截图使用示例笔记，点击图片可查看原图。

## 小猫动画

打开「我的」，点一点右上角的小猫，看看它今天想玩什么。

| 逗猫棒 | 玩具鼠 | 打呼噜 |
| :---: | :---: | :---: |
| [![小猫盯着晃动的小鱼，抬爪去够](docs/cats/wand.gif)](docs/cats/wand.gif) | [![小猫摇着蓬松的尾巴，伸爪拨动玩具鼠](docs/cats/mouse.gif)](docs/cats/mouse.gif) | [![小猫闭眼打呼噜，三个 Z 依次浮现](docs/cats/snore.gif)](docs/cats/snore.gif) |

<details>
<summary>展开另外 8 个动作</summary>

| 被摸头 | 撒娇 | 炸毛 | 午餐 |
| :---: | :---: | :---: | :---: |
| [![小猫闭起眼睛，头顶飘出爱心](docs/cats/pet.gif)](docs/cats/pet.gif) | [![小猫歪头撒娇，脸颊泛红](docs/cats/clingy.gif)](docs/cats/clingy.gif) | [![小猫露出尖牙，耳边冒出红色怒符](docs/cats/fierce.gif)](docs/cats/fierce.gif) | [![小猫守着冒热气的鱼碗](docs/cats/noon.gif)](docs/cats/noon.gif) |
| **伸懒腰** | **眨眼** | **跳一下** | **喵一声** |
| [![小猫闭着眼睛伸懒腰](docs/cats/stretch.gif)](docs/cats/stretch.gif) | [![小猫俏皮地眨了一下眼](docs/cats/wink.gif)](docs/cats/wink.gif) | [![小猫眯着眼睛向上跳起](docs/cats/jump.gif)](docs/cats/jump.gif) | [![小猫张嘴喵了一声](docs/cats/meow.gif)](docs/cats/meow.gif) |

</details>

## 功能

- **文档与文件夹**：新建、重命名、移动、收藏、置顶 / 取消置顶、删除；置顶优先于名称、类型、时间及手动排序，置顶项浅灰底、标题后带图钉，编辑页顶栏也有标记，并随备份保留；回收站保留至手动彻底删除
- **整理**：长按多选，批量置顶 / 收藏 / 移动 / 删除；长按拖动调整顺序（手动排序），置顶项之间也可拖动换位；按文件名、类型、创建时间、更新时间排序；列表 / 缩略图两种视图
- **密码空间**：在「文件」顶部点击进入，与「我的桌面」仅通过顶部点击切换；内部可左右滑动切换「收藏 / 动态密码 / 普通密码」，收藏条目单独归类，字母索引支持按拼音定位和跟手波浪动画；数量右侧可按字母、增加时间或修改时间排序，重复点击当前排序切换正反序并记住选择，倒序时字母栏同步倒序；保存动态密码（2FA，输入密钥或粘贴 otpauth:// 链接，实时显示验证码）和普通密码（可随机生成）；字段顺序为 名称、账号、密码（、密钥）、自定义字段，自定义字段可改名、上移 / 下移、设为隐藏、增加和删除；点一下查看全部字段并点击复制，长按收藏、编辑、复制全部字段、删除；支持搜索（不搜密码和隐藏内容）；内容用 Android Keystore 加密保存在本机，不进搜索和系统自动备份；设置备份密码后加密随本地 / 云端备份，换机输入备份密码恢复；条目有固定的「网址」和「适用的 App」
- **密码填充**（3.0）：在「我的 → 密码空间 → 密码填充」里开启后（默认关闭），同一签名的空叶键盘 / 空叶悬浮球可以通过 `content://com.kongye.docs.vault` 查找匹配的条目并填充；读取账号密码前用指纹或锁屏密码解锁，5 分钟有效、锁屏即失效；可查看最近 50 条访问记录。接口约定见 [docs/密码填充-接口与任务.md](docs/密码填充-接口与任务.md)。**不要卸载重装空叶文档**，否则密码空间的密钥会丢失
- **我的**：顶部显示文件、文件夹和收藏数量，不计回收站内的条目；收藏与首页收藏列表采用相同范围。「密码空间」设置页显示密码总数与收藏、动态密码、普通密码数量，并收纳密码备份和密码填充设置
- **首页**：「最近」「收藏」「创建」三栏，左右滑动切换
- **搜索**：搜索标题、正文和评论，可按时间和类型筛选
- **编辑器**：标题、有序 / 无序列表、待办、引用、代码块、分割线、图片、表格、链接；加粗、斜体、下划线、删除线、文字颜色、背景高亮；段落首行缩进；正文跨段选择、输入法全选（只选正文，不包含文档标题）；双击 / 长按 / 跨段选择及全选保持键盘展开，可直接输入替换；清单通过键盘纯文字剪贴板粘贴回正文时恢复可勾选状态和缩进；撤销 / 重做保持键盘展开；二级工具菜单替换键盘区域，工具栏位置和高度保持不变，面板之间切换保持展开；自定义工具栏在编辑器底部内嵌显示，平时隐藏底部操作，长按三横拖动柄后才允许拖动排序，并显示取消、恢复默认、完成三个图标；取消恢复本次打开前的顺序，完成后返回键盘
- **更新提示**：“我的 → 关于”检查 GitHub 正式 Release，发现新版本时最多显示三条重点；构建和校验细节保留在 GitHub，下载、校验与系统确认安装流程保持不变
- **Markdown 快捷输入**：`#`、`-`、`1.`、`[]`、`>`、```` ``` ````、`---` 加空格即可转换
- **评论**：选中文字添加评论，可回复、结束评论，查看全部评论；从文字样式、段落或插入工具直接切评论时共用键盘区域，避免先收回再展开；取消添加时直接恢复编辑工具栏，键盘保持展开，可立即继续编辑正文
- **文档工具**：查看目录、查找替换、文档信息
- **本地版本**：系统自动备份默认开启；编辑有变化且距上次本地版本记录超过 10 分钟时记录新版本，也可手动保存。所选版本与当前编辑正文比较：绿色为本地版本新增，红色删除线为本地版本删除；支持原文预览、恢复、生成副本和删除
- **分享**支持 PNG 长图、文字、TXT 文件和 Markdown，可自定义图片落款，也可从下载记录再次分享。
- **模板**：内置会议纪要、周报、读书笔记、待办、日记、旅行、项目计划等模板，也可以把文档存为模板
- **备份**：本地备份（系统文件夹）和云端备份（WebDAV，如坚果云），均支持自动备份、手动备份、恢复和删除备份文件
- **深色模式**：跟随系统、浅色、深色、定时切换
- **小彩蛋**　「我的」里的线条小猫会随时段变换姿态。点一下就能和它互动，看它伸懒腰、扑逗猫棒，或盯着玩具鼠摇尾巴。11 款小猫都配有动画和静态图，关闭系统动画后会显示静态图。「关于」里还有落叶动画。

键盘自带的方向键及实体键盘方向键可在正文段落之间移动光标：上下键先经过本段折行，到首行 / 末行后进入上一段 / 下一段，经过短段和空段时保留横向位置；左右键可跨段移动。快速连续按键使用最新光标位置。点击后显示的插入手柄与光标对齐，可跨段拖动，拖到正文视口边缘停留时自动滚动。

键盘方向键可停在图片前后；在图片前按换行增加空行，或直接输入图片说明，移动本身不会创建空段。未固定面板时选完格式自动返回键盘；固定工具面板后可连续点击其他段落调整格式，再次点击当前工具按钮或键盘按钮返回输入。

空叶键盘的「编辑 → 选择」与正文共用跨段选区：上键控制上手柄（选区起点），下键控制下手柄（选区终点），按实际显示行移动；左右键微调最近操作的手柄。标准 Android 输入接口统一使用整篇正文坐标，支持其他输入法通过 `setSelection`、Shift 方向键跨段移动 / 选择，以及通过撤销 / 重做菜单、`Ctrl+Z`、`Ctrl+Shift+Z`、`Ctrl+Y` 操作文档工具栏的同一套历史，包含清单、勾选和格式修改。选择和历史操作保持键盘展开。第三方键盘必须实际发送标准编辑命令；仅在键盘内部维护的旧文本历史无法由文档接管。

## 保存与备份

- 正文会自动写入应用私有目录；“系统自动备份”控制本地版本记录，不是正文保存开关。卸载应用或清除应用数据会删除这些内部文件。
- 本地 / WebDAV 文件备份与本地版本是独立设置，按各自开关和频率检查；系统后台限制可能推迟执行，不保证应用关闭时准点备份。重要内容建议手动备份，并检查备份文件可以读取。
- 文件备份包含文档、图片、仍保留的 LOCAL 本地版本、自定义模板和下载副本；已停用的 HISTORY 历史记录不再导出或恢复。账户密码和备份目录授权不导出。
- 本地备份为未加密 JSON；云端备份通过 WebDAV 上传，同样需要妥善保管。删除备份会真实删除对应本地 / 云端文件；恢复前会在应用内部另存安全备份。
- 多设备同步与上述文件备份独立，默认关闭。在「云端备份 → 多设备同步」开启，两台手机安装新版并使用相同 WebDAV 地址、账号和备份加密密码。打开应用获取其他设备更新，修改后自动上传；不同条目合并，同项并发修改保留双方版本供查看和选择，删除状态也会同步。
- 同步检查点使用备份密码加密，保存在 `KongyeDocs/sync-v1`，包含文档图片和文件夹；编辑中的文档关闭后更新。单份同步文件上限 64 MB。初次开启合并两边现有内容，旧备份仍从原来的恢复入口读取。

## 技术栈

| 项目 | 说明 |
| --- | --- |
| 语言 | Kotlin |
| 界面 | Jetpack Compose（Compose BOM 2026.09）、Material 3 |
| 存储 | 应用私有目录下的 JSON 文件（kotlinx.serialization） |
| 异步 | Kotlin Coroutines |
| 网络 | OkHttp（WebDAV 云端备份和 GitHub 版本更新） |
| 系统要求 | Android 8.0（API 26）及以上，targetSdk 36 |

## 项目结构

```
app/src/main/java/com/kongye/docs/
├── data/          数据模型、存储（Repository）、设置、模板、本地 / WebDAV 备份
├── render/        把文档绘制成分享用的长图
├── ui/
│   ├── home/      首页、文件、我的（含线条小猫、拖动排序）
│   ├── editor/    块编辑器、工具栏、评论、查找替换
│   ├── screens/   文件夹、回收站、模板、版本、备份、关于等页面
│   ├── search/    搜索
│   ├── components/ 通用组件、图标、弹窗
│   └── theme/     颜色与浅色 / 深色主题
└── util/          格式化、分享、文件读写
```

## 构建

项目当前使用 Gradle 9.8.2、Android Gradle Plugin 9.4.1、Kotlin 2.4.21，compileSdk 37、targetSdk 36、minSdk 26。本次构建使用 Android Studio 自带的 JBR。

1. 用支持上述工具链的 Android Studio 打开项目，配置兼容的 JDK 并安装 Android SDK 37
2. 等待 Gradle 同步完成后运行，或在命令行执行：

```bash
./gradlew assembleDebug
```

release 包沿用 debug 签名。自行构建时使用本机的 debug.keystore，证书可能与发布包不同；覆盖已安装的发布版本请使用 Releases 中的 APK。

下列命令中的 `DEVICE_SERIAL` 请替换为 `adb devices` 列出的目标设备序列号。

debug 包使用独立包名 `com.kongye.docs.audit` 和“空叶文档测试”名称，可与正式版本并存。真机存储回归测试使用合成数据和独立目录：

```bash
./gradlew assembleDebug assembleDebugAndroidTest assembleRelease lintRelease
adb -s DEVICE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s DEVICE_SERIAL install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s DEVICE_SERIAL shell am instrument -w com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

只检查猫碗和两种玩具动画（合成画面，含浅色 / 深色模式）：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only cats com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

置顶、分享区域和更新摘要专项检查：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v213 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

置顶样式、多选置顶、编辑页置顶标记和置顶项拖动换位专项检查：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v214 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

菜单收藏 / 置顶图标、分享区高度和下载更新弹窗专项检查：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v215 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

键盘与工具面板替换的真机专项检查（独立包名 `com.kongye.docs.docktest`，与现有测试 / 正式应用分开）：

```bash
./gradlew -PeditorDockTest=true assembleDebug assembleDebugAndroidTest
adb -s DEVICE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s DEVICE_SERIAL install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s DEVICE_SERIAL shell am instrument -w -e only dock com.kongye.docs.docktest.test/com.kongye.docs.RegressionInstrumentation
```

添加评论栏「取消」及发送专项检查（包含已输入 / 空白 / 反复取消的逐帧键盘检查，以及取消后直接继续输入）：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v217 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

密码空间（动态密码计算、加密保存、加密备份与恢复、界面）专项检查，全部使用测试用假数据：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v223 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

密码空间搜索、置顶、左右滑动、自定义字段、长按查看字段专项检查：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v224 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

密码空间点击详情、长按菜单、字段顺序与字段操作专项检查：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v225 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

编辑器插入手柄（点在字缝显示、拖动移动光标、打字后消失）专项检查：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v226 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

密码填充对外接口（开关、白名单、解锁 / 锁屏、匹配、保存、绑定、访问记录、网址与适用的 App）专项检查：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only v3 com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

键盘上下跨段光标专项检查（合成文档，覆盖输入法方向键、实体键盘、折行、空段、列表、代码块、正文边界及移动后输入）：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only cursor com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
adb -s DEVICE_SERIAL shell am instrument -w -e only cursor-handles com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
# 选字逐帧保持键盘、原生清单的键盘纯文字复制粘贴与撤销重做
adb -s DEVICE_SERIAL shell am instrument -w -e only selection-clipboard com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
# 空叶键盘联动：跨显示行和段落的选区端点、整篇共享撤销重做
adb -s DEVICE_SERIAL shell am instrument -w -e only keyboard-protocol com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
# 图片边缘光标、首尾图片换行、连续点击正文行设置序号及键盘逐帧检查
adb -s DEVICE_SERIAL shell am instrument -w -e only image-paragraph com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
# 通用接口：全文坐标、跨段正反选区、Shift 方向键、组合输入、删除、连续撤销 / 重做
adb -s DEVICE_SERIAL shell am instrument -w -e only universal-ime com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
# 交互式真机核对：等待真实点击当前输入法的移动、选择及撤销 / 重做按钮（合成文档）
adb -s DEVICE_SERIAL shell am instrument -w -e only universal-actual com.kongye.docs.audit.test/com.kongye.docs.RegressionInstrumentation
```

工具直接切评论及相关键盘回归（同上面的独立键盘测试包，共 13 项）：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only comment-handoff com.kongye.docs.docktest.test/com.kongye.docs.RegressionInstrumentation
```

编辑器内嵌自定义工具栏及键盘回归（同上面的独立键盘测试包，共 23 项，使用合成文档）：

```bash
adb -s DEVICE_SERIAL shell am instrument -w -e only toolbar-customize com.kongye.docs.docktest.test/com.kongye.docs.RegressionInstrumentation
```

## 声明

- 本项目仅用于学习 Android / Jetpack Compose 开发，不提供任何商业服务，也不会上架任何应用市场。
- 界面外观参考了「石墨文档」，相关权利归其权利人所有。
- 如果本项目的任何内容侵犯了您的权益，请通过 Issues 联系，我会立即删除。


三软件密码联动的开启方式、日常操作和手机测试清单见[联动使用说明](docs/三软件联动使用与手机测试.md)。

自动填充候选样式与可选密码生成器（3.4.3）见[使用说明](docs/自动填充列表与密码生成器.md)。
