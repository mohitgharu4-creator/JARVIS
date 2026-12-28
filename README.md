# JARVIS for Android

A bilingual (English/Hindi) voice assistant starter app for Android 6+ and Android 15 (API 35). The interface is a dark, futuristic chat screen with local conversation history. Use the mic for system speech recognition and Android text-to-speech for spoken replies. Phone actions include common app launchers, media volume, Settings, Camera, Maps, and YouTube. Search requests and chat use the optional HTTPS backend in `backend/`.

## Download the debug APK on your phone

1. Open the **Actions** tab of this repository on GitHub and select **Android debug APK**. A build also starts automatically after a push to `main`.
2. Open the newest successful run and scroll to **Artifacts**.
3. Tap **JARVIS-debug-apk** to download the ZIP, then extract `app-debug.apk` and install it. Android may ask you to allow installs from your browser or file manager. Only install APKs from a workflow run you trust.

The artifact is retained for 14 days. The workflow can also be started manually with **Actions → Android debug APK → Run workflow**.

## Connect AI and web search

Deploy the Cloudflare Worker in `backend/` and save its HTTPS URL in the app using the gear button. Follow [`backend/README.md`](backend/README.md). The OpenAI key is stored as a Cloudflare Worker secret, never in the app or this repository. Requests without a configured backend still support on-device commands and saved conversations.

## Notes and limits

- Speech recognition uses the Android speech service installed on the phone; offline recognition availability depends on the selected speech service and language packs.
- The current app explicitly supports launching common apps (Chrome, WhatsApp, Instagram, Gmail, Messages, Calculator, Phone, YouTube, Maps). Android restricts arbitrary installed-app discovery. The assistant does not perform hidden always-on microphone listening; a future wake-word service is not included.
- The app stores the most recent 40 messages on-device in private app preferences. Clear them with **Clear conversation** or the gear dialog.
- Backend web search uses DuckDuckGo Instant Answer and can return no results for queries without an instant answer.
- Android 15/API 35 target, min Android 6/API 23. Debug APK is unsigned for release distribution; do not publish it as a production release.
