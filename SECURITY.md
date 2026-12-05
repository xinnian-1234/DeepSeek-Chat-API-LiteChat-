# Security

## Reporting a vulnerability

Please report security issues privately to the maintainer of this repository rather than
opening a public issue. Include the affected version, a minimal reproduction, and the impact.
Do not include real API keys or private conversation content in a report.

## Signing keys

Never commit a keystore (`*.jks`, `*.keystore`) or its passwords to this repository.
`build/` is ignored, and the build script accepts a keystore path and passwords from
parameters or environment variables instead of embedding them.

The `.gitignore` also excludes APKs and generated test logs.

## API keys

This app is a bring-your-own-key client. API keys are stored in the app's private
SharedPreferences and are only sent to the configured API base URL as an
`Authorization: Bearer` header. Do not bundle a key in an APK or publish one in a
screenshot.

Attachments are selected through the system document picker, copied into app-private
storage, and uploaded to the configured base URL's Files API. The app does not parse
documents locally; parsing is performed by the provider. Only attach files you are willing
to send to that provider. Uploaded files remain in the provider account until removed there.
