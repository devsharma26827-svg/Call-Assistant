# Security Policy & Threat Model

## Architecture Safety Overview

AI Call Assistant is designed to run on **unrooted Android 10–15 devices** (`SELinux Enforcing`, locked bootloader) while preserving strict separation between device control, user media, and cloud AI inference.

- **No Root Required:** Telephony audio injection (`USAGE_CALL_ASSISTANT` -> `AUDIO_DEVICE_OUT_TELEPHONY_TX`) and downlink capture (`VOICE_CALL`) operate exclusively through **Shizuku (`UID 2000`)** with explicit per-app user authorization and Android 14/15 `com.android.shell` `AttributionSource` binding. Stopping Shizuku or rebooting the phone immediately revokes elevated audio routing.
- **No Unprotected Exported Components:**
  - `AssistantCallScreeningService` requires `android.permission.BIND_SCREENING_SERVICE`.
  - `AssistantInCallService` requires `android.permission.BIND_INCALL_SERVICE`.
  - `ShizukuProvider` requires `android.permission.INTERACT_ACROSS_USERS_FULL`.
  - `IncomingCallActivity`, `CallOverlayService`, and `CallActionReceiver` are all `android:exported="false"`.
- **Network & Backup Hardening:**
  - `android:allowBackup="false"` prevents API credentials, call summaries, and `.wav` call recordings from leaving the device via ADB or cloud backups.
  - `res/xml/network_security_config.xml` enforces **HTTPS/WSS TLS everywhere**, allowing cleartext only for local loopback (`127.0.0.1` / `localhost`) during local bridge or Kokoro testing.
- **Local Audio & Logs:** Two-way call `.wav` recordings (`files/call_recordings/`) and call summaries (`files/call_summary_notes.json`) remain strictly inside private app storage on the device.

## Known Development Caveats (Pre-Play-Store Roadmap)

1. **Credential Storage:** API keys (`Gemini`, `Groq`, `Deepgram`, `LiveKit`) are currently stored in private `SharedPreferences` (`assistant_phase3_config.xml`) inside the app sandbox. Before any public/Play Store distribution, migrate storage to Android Keystore-backed `EncryptedSharedPreferences` and ship a non-debuggable `release` build (`debuggable=false`).
2. **ADB / Wireless Debugging:** Keep **Wireless Debugging OFF** on untrusted public networks once Shizuku is running, and authorize only trusted applications inside Shizuku.
3. **Never Commit `.env`:** All local `.env` files are excluded via `.gitignore`. Never hardcode keys in Kotlin, Python, JavaScript, or Gradle config files.

## Reporting a Vulnerability

If you discover a security issue, credential leak risk, or permission boundary bug:

1. **Do not** open a public issue containing active API keys, tokens, or personal phone numbers.
2. Report privately to the maintainer or open a sanitized issue describing the affected component, reproduction steps, and Android version.
