# Contributing

Thanks for taking a look at LiteChat.

- Keep the app dependency-free where practical. The UI currently uses platform Android
  views rather than AndroidX/Compose.
- Match the existing Java style and keep user-facing strings in Chinese unless a localization
  layer is added.
- Do not commit keystores, API keys, `build/`, `sdk/`, APKs, or mock request logs.
- Before opening a pull request, build and install a debug-signed APK:

```powershell
$env:ANDROID_HOME = 'C:\Android\Sdk'
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17'
.\tools\build.ps1 -DebugSign -Install
```

- For network/protocol changes, test against the local mock in `mock/mock_server.py` and,
  if possible, a real API account.
- By contributing, you agree that your changes are licensed under the repository's MIT
  license.
