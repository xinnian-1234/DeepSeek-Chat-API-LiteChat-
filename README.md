# LiteChat

A lightweight, unofficial Android client for the DeepSeek API. Native Java on the Android
framework, with no AndroidX, Compose, networking, or image-loading dependencies.

The app is bring-your-own-key: it contains no API key and talks directly to the API base URL
you configure. It is **not affiliated with DeepSeek**.

## Features

- Streaming responses over SSE, with stop, retry and regenerate
- `deepseek-chat`, `deepseek-reasoner`, and `deepseek-flash` for server-side web search
- Optional web search with search progress and clickable source citations
- Web search + deep thinking = DeepSeek's deep thinking search
- Collapsible reasoning content
- Local conversation history with automatic titles, search sources, and restart recovery
- Keyword search across local conversation titles, messages and reasoning
- Swipe right from the left side to open the conversation/history drawer
- Save the current conversation as a Markdown file via the system document picker
- Per-answer and local estimated CNY cost (approximate)
- Optional auto-follow while streaming (off by default)
- Local HTML preview for fenced `html` code blocks (system WebView)
- Markdown: headings, emphasis, lists, quotes, tables, links, inline code and fenced code
- Syntax-highlighted code blocks with a copy button
- Image understanding and document Q&A through the DeepSeek Files API
- Attach images (JPEG/PNG/GIF/WebP) and documents (PDF, Word, PowerPoint, text,
  spreadsheets, ebooks), with local previews and multi-turn context
- Token usage display: total, input, output and cache-hit tokens per answer
- Local cumulative usage for the current conversation and all local conversations
- Custom system prompt, API base URL, API key, and connection test
- System light/dark theme, edge-to-edge insets, and gesture-navigation support
- No analytics, ads, or telemetry

## Screenshots

| Welcome | Web search |
| --- | --- |
| ![欢迎页](screenshots/01-welcome-light.png) | ![联网搜索](screenshots/03-search-light.png) |

| Search in dark mode | Deep thinking search |
| --- | --- |
| ![深色搜索](screenshots/04-search-dark.png) | ![深度思考搜索](screenshots/06-deep-search-light.png) |

| Token usage on a real device | Attachments on a real device |
| --- | --- |
| ![用量显示](screenshots/08-usage-phone.png) | ![图片与文件](screenshots/09-attachments-phone.png) |
| The usage row comes from the API's `usage` object. Settings shows local cumulative totals. | Images and documents are uploaded to the Files API before the chat request. |

The screenshots use the local mock server. Source titles and answers shown in them are
fictional demo data.

## Requirements

- Android 8.0 (API 26) or newer
- A DeepSeek API key from <https://platform.deepseek.com/api_keys>, or another
  OpenAI-compatible endpoint you control
- Network access to the configured API

The default endpoint is `https://api.deepseek.com`.

## Install

Download or build an APK and install it:

```bash
adb install -r LiteChat-1.4.0.apk
```

The package name is `com.litechat.app`.

## Build

The project deliberately avoids Gradle and the AndroidX dependency graph. The build script
uses the Android SDK command-line tools directly:

- JDK 17
- Android SDK with a platform (`android-36` recommended) and build-tools (`36.x` recommended)
- Python 3 (used only to add `classes.dex` to the APK)

Point the script at the SDK and JDK with environment variables or parameters:

```powershell
$env:ANDROID_HOME = 'C:\Android\Sdk'
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17'
```

### Local debug build

```powershell
.\tools\build.ps1 -DebugSign -Install
```

This creates a local debug key under `build/` (ignored by git) and installs the APK on a
connected device. The debug key is only for development.

### Unsigned build

```powershell
.\tools\build.ps1
```

The output is `build/LiteChat-unsigned.apk`; sign it before distributing.

### Release build

Create a release keystore outside the repository and keep it secret:

```powershell
keytool -genkeypair -keystore "$HOME\private\litechat-release.jks" `
  -alias litechat -keyalg RSA -keysize 4096 -validity 10000
```

Build with its password supplied through environment variables:

```powershell
$env:LITECHAT_STORE_PASS = '...'
$env:LITECHAT_KEY_PASS = '...'
.\tools\build.ps1 -Keystore "$HOME\private\litechat-release.jks" -KeyAlias litechat
```

The signed APK is written to `build/LiteChat-<version>.apk`. Never commit the keystore or
passwords; `.gitignore` excludes `*.jks`, `*.keystore`, `build/` and APK files.

The build script is written for Windows PowerShell. The source tree itself is plain Java and
Android resources, so equivalent command-line builds can be run elsewhere with the same SDK
tools.

## Web search

The search chip sets the model to `deepseek-flash` and declares the server-side
`deepseek_web_search` tool in the Chat Completions request. Thinking is explicitly disabled
for normal web search and enabled for deep thinking search. Search and fetching happen on the
API provider's servers; the app only renders the returned results and citations.

The app does not include a search-service API key. Search is provided by the DeepSeek API and
is subject to its pricing, rate limits, availability and terms. See
[DeepSeek Web Tools](https://api-docs.deepseek.com/guides/web_tools/).

If you distribute a public app or service, review the provider's current terms and safety
requirements, including content safety checks, before release.

## Token usage

Completed answers show the token counts returned by the API:

- total tokens
- input (prompt) tokens
- output (completion) tokens
- cache-hit input tokens when the provider returns `prompt_cache_hit_tokens`
  (or OpenAI's `prompt_tokens_details.cached_tokens`)

Settings → 本地用量 shows the sum for the current conversation and for all conversations
stored on this device. Deleting conversations reduces the local total. These figures come
from API `usage` fields; they are **not** an account balance or a price quote. If an
OpenAI-compatible gateway omits usage, the row is not shown. Requests set
`stream_options.include_usage = true`; DeepSeek also includes usage in the final SSE chunk.

## Search and export

The search button in the top bar opens a local keyword search over every conversation
title, message and reasoning text. Results show a snippet and open the conversation
directly. Search is entirely on-device; nothing is sent to the API.

Settings → 数据 → 保存当前对话到本地 writes a Markdown file through Android's
`ACTION_CREATE_DOCUMENT` picker. It includes the title, model, user/assistant messages,
attachment names, sources and token/cost estimates. The file is written only to the
location you choose.

## Cost estimates

Completed answers and the "本地用量" section show an estimated CNY cost:

- The table follows the provider's published USD prices for Flash and Pro, including
  peak/off-peak rates. Peak is 01:00–04:00 and 06:00–10:00 UTC on weekdays.
- `deepseek-reasoner` is estimated with Pro prices; `deepseek-chat` and `deepseek-flash`
  with Flash prices.
- Cached input is billed at the cache-hit rate and the remaining input at the miss rate.
- A fixed USD/CNY rate of 7.2 is used. Chinese public holidays, file-parsing page charges,
  exchange-rate changes and provider price changes are **not** included. Treat this as an
  estimate, not a bill. The current official page is
  <https://api-docs.deepseek.com/quick_start/pricing>.

![费用与折叠来源](screenshots/11-cost-sources-phone.png)

By default, LiteChat does not auto-scroll while a response is generating. New lines are
added below the viewport and you can read at your own pace. Settings → 生成时自动跟随
turns on an opt-in follow mode; it only follows while the user is not touching the chat,
and a drag stops it. Scrolling is debounced and only one follow scroll is posted per render,
so content growth does not fight a held finger.

Swipe right from the left 26% of the screen to open the history/drawer:

![右滑历史](screenshots/12-swipe-history-phone.png)

### HTML preview

Fenced code blocks tagged `html`/`htm` have a **预览** action. The HTML is written to the
app cache and opened in the system WebView, with JavaScript enabled for local preview;
external links open in the normal browser. The APK stays small because WebView is provided
by Android, so no separate "extended" build is needed. This is a preview, not a sandboxed
untrusted-code environment: only preview HTML you trust.

## Images and files

The composer's paperclip button opens an in-app attachment sheet for choosing an image or a
file; the actual file selection uses Android's system document picker (SAF). Up to six
attachments can be added to one message.

![附件选择](screenshots/10-attachment-sheet.png)

| Kind | Formats | Upload purpose |
| --- | --- | --- |
| Image | JPEG, PNG, GIF, WebP | `user_data` |
| Document | PDF, DOC, DOCX, PPT, PPTX | `rich_layout_recognition` (text + figures) |
| Text / data | TXT, MD, CSV, JSON, XML, source code | `user_data` |
| Sheets / ebooks | XLS, XLSX, EPUB, MOBI | `user_data` |

Each attachment is copied into the app's private files directory for previews and history,
then uploaded with `POST /files`. The returned `file_id` is inserted into the user message as
a `{"type":"file","file_id":"..."}` content block, and the request uses `deepseek-flash`.
Local copies let sent images and file chips render after a restart. A document is parsed
during upload, so the first send can take longer; the composer shows an upload/parse status.

Multi-turn conversations keep the `file_id` blocks in the message history, so follow-up
questions about the same image or document remain in context and continue to use
`deepseek-flash`.

Uploaded files remain in the provider account after a local conversation is deleted. There is
no download endpoint for uploads, and this app does not currently delete them server-side; use
the provider's console/API if you need to remove them. Images and documents are sent to the
configured API endpoint; do not attach sensitive files unless you trust that endpoint.

## Local mock

`mock/mock_server.py` emulates Chat Completions with streaming, reasoning, web-search events,
source citations, the final `server_tool_calls` / `annotations` fields, and `POST /files` for
image/document uploads. It returns mock `file-api-...` IDs and recognizes `file` content
blocks in chat requests. It is only for development and uses obvious example sources.

```powershell
python mock\mock_server.py
adb reverse tcp:8787 tcp:8787
```

In the app's settings, set the API base URL to `http://127.0.0.1:8787` and any API key,
for example `sk-test`. HTTP cleartext is permitted only for loopback and the Android
emulator host (`127.0.0.1`, `localhost`, `10.0.2.2`).

## Privacy and security

- The API key is stored in the app's private `SharedPreferences`; conversations are stored in
  its private files directory. Android cloud backup is disabled.
- Data is not encrypted at rest by the app beyond Android's per-app sandbox.
- Messages, history, attachments and any enabled search requests are sent to the configured
  API endpoint. Attachments are copied into app-private storage before upload. There is no
  telemetry.
- This is a bring-your-own-key client. Do not embed a real API key in a build or screenshot.

See [PRIVACY.md](PRIVACY.md) and [SECURITY.md](SECURITY.md) for details.

## Project layout

```text
app/src/main/java/com/litechat/app/
  data/       Settings, message/attachment models, JSON conversation store
  net/        HttpURLConnection/SSE client, Files API upload, web-tool parsing
  ui/         Activity, attachments, message bubbles, Markdown rendering, logo
  util/       Small view/theme helpers and image thumbnails
app/src/main/res/
  values/ values-night/ drawable/ mipmap-anydpi*/
mock/         Local OpenAI-compatible mock server
tools/        build.ps1, package_apk.py
screenshots/  Demo screenshots (mock data)
```

## Known limitations

- Unofficial project. DeepSeek model names, API behaviour and branding belong to their owners.
- No voice input, camera capture, or URL-reading UI yet. Images and documents are selected
  through the system picker; web search is the only server-side tool currently exposed.
- Search results are only available when the provider returns `sources` / `annotations`; the
  model decides whether searching is needed. Source cards are collapsed under
  "参考来源 · N" by default and expand on tap.
- Token usage is shown only when the API returns a `usage` object. Cost is an estimate and
  not the billed amount.
- Conversation import/restore is not implemented; the Markdown export is intentionally
  one-way and lossy. A versioned JSON backup/import format is future work.
- No custom file browser. The in-app attachment sheet launches Android SAF; adding a custom
  browser would require broad media/storage permissions and careful scoped-storage handling.
- Image/file understanding requires a `deepseek-flash`-compatible endpoint with Files API
  support. Uploaded files are not deleted when local chats are deleted.
- Multi-modal requests are not sent to lightweight gateways that only proxy chat completions;
  the Files API endpoint must be reachable at the same base URL.
- No encryption-at-rest for the API key or local chat history.
- All message views are kept in memory; very long conversations may use significant memory.

## Verification

- Android 15 (API 35) emulator: onboarding, streaming, stop/retry/regenerate, reasoning,
  web search and deep thinking search, citations, multi-turn history, Markdown/tables/code,
  settings, light/dark mode and restart recovery.
- Android 16 phone: installed the 1.4.0 build and verified conversation keyword search,
  Markdown export, token-cost estimates, collapsed source cards, swipe-to-history,
  streaming without auto-scroll, image/file attachments and usage against the local mock
  server.
- 1.2.1 fixed streaming re-renders and replaced the system-style attachment chooser with
  an in-app bottom sheet. The Android document picker itself is the system SAF UI and
  cannot be restyled by the app.
- No real DeepSeek API key was used for testing, so real image/file understanding and billed
  usage have not been verified. The client follows the documented Files API and
  OpenAI-compatible `file`/`usage` shapes.

## Changelog

### 1.4.0

- Optional "生成时自动跟随" setting (off by default); follows only when the user is not
  touching the chat, with one debounced scroll per render.
- Swipe right from the left side to open the conversation/history drawer.
- HTML preview button for fenced `html`/`htm` code blocks using the system WebView; the
  APK remains small, so no separate lite/extended split is needed.
- Import of conversation backups and a custom in-app file browser are not included in this
  release (see Known limitations).

### 1.3.0

- Keyword search over all local conversation titles and message content.
- Export the current conversation to a Markdown file.
- Estimated CNY cost per answer and for local conversations, using Flash/Pro peak and
  off-peak prices (fixed USD/CNY rate).
- Web-source cards are collapsed under "参考来源 · N" by default.
- Streaming no longer auto-scrolls; the answer grows below the viewport and the user
  scrolls when ready. This removes the remaining scroll/jitter loop during fast responses
  and web-search status updates.

### 1.2.1

- Fixed flicker/jitter while fast responses or web-search status updates stream: the bubble
  now updates existing content/reasoning/waiting views instead of rebuilding every 70 ms.
- Debounced auto-scroll and widened the streaming "follow bottom" threshold so content
  growth does not fight the user's scroll position.
- Replaced the plain attachment dialog with a bottom sheet for choosing images or files.

### 1.2.0

- Image understanding and document Q&A through the DeepSeek Files API.
- Local previews and persistent attachment metadata.
- `file` content blocks in multi-turn chat history.

## License

MIT. See [LICENSE](LICENSE).

DeepSeek and the DeepSeek name are trademarks of their respective owners. This project is an
independent, unofficial client; the MIT license does not grant any rights to those marks.
