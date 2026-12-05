# Privacy

LiteChat is a local, bring-your-own-key Android client.

## What is stored on the device

- Your API key, in the app's private `SharedPreferences`.
- Your conversations, including message content, reasoning text, web sources and attachment metadata, in the app's private files directory.
- Copies of selected images and documents, in the app's private `files/attachments/` directory, so previews and history survive a restart.
- Your display preferences, such as light/dark mode follows the system and does not need separate storage.

The application disables Android cloud backup (`android:allowBackup="false"`). Data is not
encrypted at rest by the app; it relies on Android's per-app sandbox. Anyone with root access
to the device, or an unlocked/compromised device, may be able to read it.

## What is sent over the network

When you send a message, the app sends it to the API base URL configured in Settings
(`https://api.deepseek.com` by default), together with the conversation history and any
enabled tool declarations. If web search is enabled, search queries and the related request
are processed by the API provider. If you attach images or documents, their contents are
uploaded to the provider's Files API before the chat request; the provider stores the uploaded
file and returns a `file_id`. The app does not operate any server of its own.

The app has no analytics, advertising, crash-reporting or telemetry SDK. It does not read
your contacts, location, files or other apps.

## Third parties

The default API provider is DeepSeek. Its own privacy policy and API terms apply to data it
processes. This project is not affiliated with DeepSeek.

## Removing your data

Clear a conversation in the app, use "Clear all conversations", or clear the app's storage
from Android settings. Uninstalling the app removes its private data, including local
attachment copies. Uploaded Files API objects are stored by the API provider and are **not**
deleted by clearing local chats or uninstalling LiteChat; remove them through the provider's
console or API if needed.
