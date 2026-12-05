# LiteChat

一个轻量、非官方的 DeepSeek Android 客户端。使用原生 Java 和 Android Framework，
不依赖 AndroidX、Compose、第三方网络库或图片加载库。

应用采用“自带 API Key”模式：安装包内不含任何 Key，所有请求直接发送到你配置的
API 地址。本项目与 DeepSeek 官方无隶属关系。

> **源码包说明**
>
> 1.5.0 之前的版本尚未保留源码包。当前仓库和发布页只提供 **1.5.0 及之后版本**的源码包；
> 旧版本 APK 也不再作为源码构建依据。

## 功能

- SSE 流式回复，支持停止、重试、重新生成
- `deepseek-chat`、`deepseek-reasoner`、`deepseek-flash`
- 可选联网搜索，显示搜索进度和可点击来源
- 联网搜索 + 深度思考 = 深度思考搜索
- 可折叠的思考过程
- 本地对话历史、自动标题、重启恢复
- 本地关键词搜索：标题、消息、思考内容
- 右滑任意位置打开历史对话抽屉
- 当前对话导出为 Markdown 文件
- Token 用量与人民币费用估算
- 每日/每周 Token 或人民币用量上限
- 生成时自动跟随开关（默认关闭）
- 图片识图、PDF/Word/PPT/文本等文件理解
- 搜索来源折叠
- HTML 代码块本地预览（系统 WebView）
- Markdown 标题、列表、引用、表格、链接、行内代码、代码块
- 代码高亮与复制
- 深浅色跟随系统、边到边布局、手势导航适配
- 无广告、无统计、无遥测

## 截图

以下截图使用本地 mock 数据，页面中的来源和回答均为演示内容。

| 欢迎页 | 联网搜索 |
| --- | --- |
| ![欢迎页](screenshots/01-welcome-light.png) | ![联网搜索](screenshots/03-search-light.png) |

| 深色搜索 | 深度思考搜索 |
| --- | --- |
| ![深色搜索](screenshots/04-search-dark.png) | ![深度思考搜索](screenshots/06-deep-search-light.png) |

| Token 用量（真机） | 图片/文件附件（真机） |
| --- | --- |
| ![用量](screenshots/08-usage-phone.png) | ![附件](screenshots/09-attachments-phone.png) |

| 附件选择面板 | 费用与折叠来源 |
| --- | --- |
| ![附件选择](screenshots/10-attachment-sheet.png) | ![费用与来源](screenshots/11-cost-sources-phone.png) |

| 右滑历史对话（真机） |  |
| --- | --- |
| ![右滑历史](screenshots/12-swipe-history-phone.png) |  |

## 下载与安装

- APK：`LiteChat-1.5.0.apk`
- 源码包：`LiteChat-1.5.0-source.zip`

> 1.5.0 之前的版本未保留源码包；请以 1.5.0 及之后的源码包为准。

```bash
adb install -r LiteChat-1.5.0.apk
```

APK 使用独立发布密钥签名。不要把 keystore、密码或 API Key 提交到仓库。

## 环境要求

- JDK 17
- Android SDK Platform 36
- Android Build Tools 36.0.0
- Windows PowerShell（构建脚本针对 Windows 编写）

最低 Android 8.0（API 26），目标 API 35。

## 构建

```powershell
$env:ANDROID_HOME = "C:\Android\Sdk"
.\tools\build.ps1 -SdkRoot $env:ANDROID_HOME `
  -JdkHome "C:\Program Files\Eclipse Adoptium\jdk-17"
```

调试签名构建：

```powershell
.\tools\build.ps1 -SdkRoot $env:ANDROID_HOME -JdkHome $jdk -DebugSign
```

输出位于 `build/LiteChat-<版本>.apk`。构建脚本使用
`aapt2 -> javac -> d8 -> zipalign -> apksigner`，不依赖 Gradle。

未签名构建：

```powershell
.\tools\build.ps1 -SdkRoot $env:ANDROID_HOME -JdkHome $jdk -Unsigned
```

## 发布签名

请在仓库外创建并保管 keystore：

```powershell
keytool -genkeypair -keystore "$HOME\private\litechat-release.jks" `
  -alias litechat -keyalg RSA -keysize 4096 -validity 10000
```

通过环境变量传入密码：

```powershell
$env:LITECHAT_STORE_PASS = '...'
$env:LITECHAT_KEY_PASS = '...'
.\tools\build.ps1 -SdkRoot $env:ANDROID_HOME -JdkHome $jdk `
  -Keystore "$HOME\private\litechat-release.jks" -KeyAlias litechat
```

正式 keystore 和密码绝不能提交到仓库。`.gitignore` 已排除 `*.jks`、`*.keystore`、
`build/`、APK 和日志。

## 联网搜索

在输入框下方开启“联网搜索”后，请求会带上服务端搜索工具声明。搜索由 API 服务端执行，
应用只负责显示进度、来源和最终回答。搜索来源由 API 返回，未返回时不会伪造。

搜索会按服务商规则计费；2026-11-18 之后，官方服务端搜索/抓取工具调用本身不再单独
计费，结果会作为上下文 token 计费。具体以官方页面为准：
<https://api-docs.deepseek.com/guides/web_tools>

## Token 用量

每条完成回复会显示 API 返回的 usage：

- 总 tokens
- 输入 tokens
- 输出 tokens
- 缓存命中 tokens（若返回 `prompt_cache_hit_tokens` 或
  `prompt_tokens_details.cached_tokens`）

设置页的“本地用量”统计当前对话和全部本地对话。删除对话后本地统计会减少。
请求已启用 `stream_options.include_usage = true`；若兼容网关不返回 usage，
应用不会显示该行。

## 费用估算

费用按官方美元价和峰谷时段估算，并固定按 **1 USD = 7.2 CNY** 换算：

- Flash：缓存命中 $0.006 / 未命中 $0.30 / 输出 $1.20（每百万 tokens，峰时）
- Pro：缓存命中 $0.044 / 未命中 $1.32 / 输出 $3.96
- 谷时按峰时五折
- 峰时：工作日 UTC 01:00–04:00、06:00–10:00

`deepseek-reasoner` 按 Pro 估算，`deepseek-chat` 和 `deepseek-flash` 按 Flash 估算。

注意：这是估算，不是账单；未计中国法定节假日、文件解析费、汇率波动和官方价格调整。
官方价格页：<https://api-docs.deepseek.com/quick_start/pricing>

## 用量限制

设置 → 用量限制：

- 选择每日或每周统计
- Token 上限，0 或留空表示不限
- 人民币上限，留空表示不限

发送或重新生成前，应用会用本地保留的回复统计当前周期用量；达到任一上限就阻止请求。
这是本地保护，不是服务商额度：删除对话会降低本地统计；单条正在生成的回复仍可能让
用量略微超过上限。

## 图片与文件

输入框左侧回形针按钮打开附件面板；真正的文件选择使用 Android 系统文件选择器（SAF）。
单条消息最多 6 个附件。

| 类型 | 支持格式 | 上传 purpose |
| --- | --- | --- |
| 图片 | JPEG、PNG、GIF、WebP | `user_data` |
| 文档 | PDF、DOC、DOCX、PPT、PPTX | `rich_layout_recognition` |
| 文本/数据 | TXT、MD、CSV、JSON、XML、源码 | `user_data` |
| 表格/电子书 | XLS、XLSX、EPUB、MOBI | `user_data` |

附件会先复制到应用私有目录，再通过 `POST /files` 上传；返回的 `file_id` 会作为
`{"type":"file","file_id":"..."}` 放进用户消息，使用 `deepseek-flash`。多轮对话会
继续携带历史 file_id，从而保留图片/文档上下文。

上传的文件会保留在服务商账户中，删除本地对话不会删除服务端文件；本应用目前也不
提供服务端文件删除入口。不要上传不信任或敏感的文件。

## 搜索、导出与历史

- 顶栏搜索按钮：搜索全部本地对话的标题、消息和思考内容
- 搜索完全在本地执行，不上传
- 设置 → 数据 → 保存当前对话到本地：通过系统保存页面导出 Markdown
- 导出内容包含消息、附件名称、来源、usage 和费用估算
- 右滑聊天区域任意位置可打开历史抽屉；横向距离约 80dp 触发

导出是单向 Markdown，不可直接导入恢复；带版本号的 JSON 导入/备份尚未实现。

## 自动跟随与滚动

默认情况下，生成回复时不会自动滚动；内容在下方增长，用户自行滑动阅读。

设置 → 对话偏好 → 生成时自动跟随：

- 默认关闭
- 仅在用户没有按住屏幕时跟随
- 用户拖动后立即停止
- 每次渲染最多提交一次去抖滚动

## HTML 预览

带 `html` / `htm` 标记的代码块会出现“预览”按钮。HTML 会写入应用缓存，并在系统
WebView 中打开；外部 http(s) 链接交给系统浏览器。

这是本地预览，不是不可信代码沙箱。只预览你信任的 HTML。由于 WebView 由 Android
系统提供，APK 不需要内置 Chromium，也不存在 100MB 分版问题。

## 本地 mock

`mock/mock_server.py` 模拟 Chat Completions、流式输出、思考、联网搜索事件、来源、
usage 和 `POST /files` 上传。只用于开发测试。

```powershell
python mock\mock_server.py
adb reverse tcp:8787 tcp:8787
```

在应用设置中把 API 地址改为 `http://127.0.0.1:8787`，Key 可填 `sk-test`。
HTTP 明文仅允许回环地址和模拟器宿主地址（`127.0.0.1`、`localhost`、`10.0.2.2`）。

## 隐私与安全

- API Key 保存在应用私有 SharedPreferences
- 对话和附件副本保存在应用私有目录
- 已关闭 Android 云备份
- 数据未额外加密，依赖 Android 应用沙箱
- 消息、历史、附件和启用的搜索会发送到配置的 API 地址
- 无统计、广告、崩溃上报或遥测 SDK
- 不要把真实 API Key 写进安装包、截图或仓库

详见 [PRIVACY.md](PRIVACY.md) 和 [SECURITY.md](SECURITY.md)。

## 项目结构

```text
app/src/main/java/com/litechat/app/
  data/       设置、消息/附件模型、JSON 对话存储
  net/        HttpURLConnection/SSE、Files API 上传、联网工具解析
  ui/         主界面、附件、消息气泡、Markdown、HTML 预览
  util/       主题/视图辅助、缩略图、价格估算
app/src/main/res/
  values/ values-night/ drawable/ mipmap-anydpi*/
mock/         本地 OpenAI 兼容 mock
tools/        build.ps1、打包脚本
screenshots/  演示截图（mock 数据）
```

## 已知限制

- 非官方项目；DeepSeek 名称、模型和品牌归其所有者
- 不支持语音、相机拍摄、URL 读取；联网搜索是唯一的服务端工具
- 来源卡片折叠显示，点开后仍跳系统浏览器，没有内置网页阅读器
- 关键词搜索为内存线性搜索，没有倒排索引/拼音/模糊匹配
- 没有对话 JSON 导入/恢复；Markdown 导出不可逆
- 没有自定义文件浏览器，附件选择走 Android SAF
- 费用为估算，不是账单
- 用量限制是本地统计，不是服务商侧限制
- HTML 预览不是安全沙箱
- 未做 API Key/本地对话的额外加密
- 长对话会占用较多内存；历史最多保留 80 个对话

## 验证

- Android 15 模拟器：首次引导、流式输出、停止/重试、深度思考、联网搜索、来源、
  多轮、Markdown/表格/代码块、深浅色、重启恢复
- Android 16 真机：搜索、Markdown 导出、费用、折叠来源、右滑历史、附件与
  Files API 上传、usage、无自动滚动
- 1.5.0 新增额度限制和全屏右滑手势；已编译安装，额度边界建议用很小的上限实测
- 测试使用本地 mock 和 `sk-test`，未使用真实 API Key；真实计费/识图/文件解析需
  用户填入自己的 Key 后验证

## 更新日志

### 1.5.0

- 每日/每周 Token 或人民币用量上限
- 右滑手势改为任意位置、按横向距离触发

### 1.4.0

- 生成时自动跟随开关（默认关闭）
- 右滑历史抽屉
- HTML 代码块预览

### 1.3.0

- 对话关键词搜索
- 当前对话 Markdown 导出
- 人民币费用估算
- 来源卡片折叠
- 流式生成停止自动滚动

### 1.2.1

- 修复流式快速更新抖动
- 附件选择改为应用内底部面板

### 1.2.0

- 识图与文件理解
- 附件预览、多轮 file_id 上下文

### 1.1.0

- Token 用量显示与本地累计统计

### 1.0.0

- 首个版本：流式对话、联网搜索、Markdown、深浅色

## 许可证

MIT。详见 [LICENSE](LICENSE)。
