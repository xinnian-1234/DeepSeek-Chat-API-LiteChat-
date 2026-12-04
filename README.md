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
- Markdown: headings, emphasis, lists, quotes, tables, links, inline code and fenced code
- Syntax-highlighted code blocks with a copy button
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

| Token usage on a real device |  |
| --- | --- |
| ![用量显示](screenshots/08-usage-phone.png) | The usage row comes from the API's `usage` object. Settings shows local cumulative totals. |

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
adb install -r LiteChat-1.1.0.apk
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

## Local mock

`mock/mock_server.py` emulates Chat Completions with streaming, reasoning, web-search events,
source citations, and the final `server_tool_calls` / `annotations` fields. It is only for
development and uses obvious example sources.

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
- Messages, history, and any enabled search requests are sent to the configured API endpoint.
  There is no telemetry.
- This is a bring-your-own-key client. Do not embed a real API key in a build or screenshot.

See [PRIVACY.md](PRIVACY.md) and [SECURITY.md](SECURITY.md) for details.

## Project layout

```text
app/src/main/java/com/litechat/app/
  data/       Settings, message model, JSON conversation store
  net/        HttpURLConnection/SSE client and web-tool event parsing
  ui/         Activity, message bubbles, Markdown rendering, logo
  util/       Small view/theme helpers
app/src/main/res/
  values/ values-night/ drawable/ mipmap-anydpi*/
mock/         Local OpenAI-compatible mock server
tools/        build.ps1, package_apk.py
screenshots/  Demo screenshots (mock data)
```

## Known limitations

- Unofficial project. DeepSeek model names, API behaviour and branding belong to their owners.
- No image understanding, voice, file input, or URL-reading UI yet. Web search is the only
  server-side tool currently exposed.
- Search results are only available when the provider returns `sources` / `annotations`; the
  model decides whether searching is needed.
- Token usage is shown only when the API returns a `usage` object. The app does not query
  account balance or calculate the billed amount.
- No encryption-at-rest for the API key or local chat history.
- All message views are kept in memory; very long conversations may use significant memory.

## Verification

- Android 15 (API 35) emulator: onboarding, streaming, stop/retry/regenerate, reasoning,
  web search and deep thinking search, citations, multi-turn history, Markdown/tables/code,
  settings, light/dark mode and restart recovery.
- Android 16 phone: installed the 1.1.0 build and verified the token usage row and local
  cumulative statistics against the local mock server.
- No real DeepSeek API key was used for testing, so real billed usage has not been verified;
  the client follows the documented OpenAI-compatible `usage` shape and requests
  `stream_options.include_usage`.

## License

MIT. See [LICENSE](LICENSE).

DeepSeek and the DeepSeek name are trademarks of their respective owners. This project is an
independent, unofficial client; the MIT license does not grant any rights to those marks.
