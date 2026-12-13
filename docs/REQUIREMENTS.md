# Requirements Specification (PRD & Technical Requirements)

## 1. Supported Android Devices & System Requirements

| Requirement | Specification | Notes |
|---|---|---|
| **Android Version** | Android 10 (`API 29`) – Android 15 (`API 35+`) | Built with `compileSdk = 36`, `targetSdk = 35`, `minSdk = 29`. |
| **Root Status** | **Not Required (Unrooted)** | Tested on unrooted `TECNO KM8` (`Android 15`, `SELinux Enforcing`, `flash.locked = 1`). |
| **Java / Build Toolchain** | JDK 17+, Android Gradle Plugin `9.1.1`, Kotlin `2.2.10` | Managed via Gradle Wrapper (`./gradlew` / `gradlew.bat`). |
| **Shizuku Companion App** | `moe.shizuku.privileged.api` (Play Store, Free) | Required **only** for `SHIZUKU_TELEPHONY` direct call audio TX/RX without root or call forwarding. |
| **Optional Sidecar Tools** | Python `3.11+` (`voice-agent/`), Node.js `18+` (`voip-bridge/`) | Required **only** if deploying `SILENT_VOIP_BRIDGE` with LiveKit SIP & Carrier Conditional Call Forwarding. |

---

## 2. Android Permissions & System Roles

### Official Android System Roles (`RoleManager`)
1. **`ROLE_CALL_SCREENING`** (`AssistantCallScreeningService`) — Identifies incoming callers immediately, suppresses spam/blocked numbers, and triggers screening logs.
2. **`ROLE_DIALER`** (`AssistantInCallService`) — Required to display custom Liquid Glass call UI, manage call lifecycle (`Call.answer()`, `Call.disconnect()`), toggle Speaker/Bluetooth/Mute via `CallEndpoint`, and execute the 7-second auto-pickup workflow.

### Runtime & Special Permissions (`AndroidManifest.xml`)
- **Telecom & Contacts:** `READ_PHONE_STATE`, `READ_CALL_LOG`, `READ_CONTACTS`, `WRITE_CONTACTS`, `CALL_PHONE`, `ANSWER_PHONE_CALLS`, `MANAGE_OWN_CALLS`
- **Voice & Audio:** `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `FOREGROUND_SERVICE_PHONE_CALL`, `FOREGROUND_SERVICE_MICROPHONE`
- **Overlay & Reliability:** `SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`, `WAKE_LOCK`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
- **Network & Shizuku:** `INTERNET`, `rikka.shizuku.permission.API_V23`

---

## 3. API Keys & Credentials Matrix

| Credential | Used in Direct Shizuku Mode (`SHIZUKU_TELEPHONY`)? | Used in Cloud Bridge Mode (`SILENT_VOIP_BRIDGE`)? | Purpose |
|---|---|---|---|
| **`DEEPGRAM_API_KEY`** | **Required** | **Required** | Real-time caller Speech-to-Text (`Deepgram nova-3`), plus backup TTS (`aura-2-andromeda-en`). |
| **`GEMINI_API_KEY_1..3`** | **Required (Primary)** | **Required (Primary)** | `gemini-2.5-flash` response generation (auto-rotates keys on HTTP `429`), Whisper phrasing, and call summary creation. |
| **`GROQ_API_KEY`** | **Recommended (Backup)** | **Recommended (Backup)** | Automatic failover (`qwen3.8-27b`, `gpt-oss-20b`, `llama-3.1-8b-instant`) if all 3 Gemini keys hit quota limits. |
| **Edge Neural TTS** (`hi-IN-SwaraNeural`, `en-IN-NeerjaExpressiveNeural`) | **Active (₹0 / No Key)** | Optional | Natural human-like Hinglish/English voice via `EdgeNeuralTtsClient` (`Sec-MS-GEC` v2). |
| **Shizuku (`UID 2000`)** | **Required (₹0 / No Key)** | Not needed | Local `newProcess` telephony uplink TX + `VOICE_CALL` RX bridge without root. |
| **`LIVEKIT_URL` / `API_KEY` / `API_SECRET`** | **Not used** | **Required** | Powers WebRTC/SIP media room only when using `voice-agent/` Cloud Bridge + Carrier CCF (`*61*`). |
| **`KOKORO_TTS_URL`** | Optional (auto-skipped when offline) | Optional | Self-hosted offline Kokoro-FastAPI TTS endpoint (`http://localhost:8880`). |

---

## 4. Functional Requirements Coverage

1. **All-Caller 7-Second Auto-Pickup:** Incoming calls ring normally on the owner's device for configurable `3–14s` (`7s` default) before auto-answering into AI Assistant mode.
2. **Zero Meeting Noise (`SHIZUKU_TELEPHONY`):** Mutes owner's cellular mic and injects AI audio directly into `AUDIO_DEVICE_OUT_TELEPHONY_TX` (`routedType=18`) with zero speaker playback.
3. **Two-Way Caller Speech Capture (`RX`):** Opens `AudioRecord` (`VOICE_CALL` Mono/Stereo, `VOICE_DOWNLINK`, fallback candidates) using `com.android.shell` `AttributionSource(2000)`, adaptive VAD, and up to `12x` gain normalization.
4. **Dynamic-Island Handover & Whisper Overlay:** Shows live Caller/AI bubbles, private **Whisper Message Box**, and 1-tap `Take Over Call` / `Handover to AI` morphing pill.
5. **Owner Identity Customization:** Configurable `ownerName` (`Dev Sir` default) applied to greeting, Gemini/Groq prompts, and offline/Whisper responses.
6. **Dialer UX & Call History Replay:** `Recents`, `Contacts` (full CRUD + photo picker + long-press actions + blocklist), T9 predictive `Keypad`, plus **Chat-Style Transcript & Two-Way `.wav` Voice Recording Player** inside both `Recents` and `Contact Profile`.

---

## 5. Non-Functional Requirements

- **Latency Target:** `< 3.5s` typical AI response turnaround (`520ms` trailing VAD, `90ms` post-TX listen restart, `thinkingBudget = 0`, 8–15 word conversational turns, pre-warmed greeting cache during 7s ring).
- **Security & Privacy:** `android:allowBackup="false"`, TLS-enforced `network_security_config.xml`, zero hardcoded keys in source, local storage for `.wav` call recordings and call summaries.
- **Testability:** Pure JVM unit tests for key rotation, Gemini failover, Edge DRM vector parity, PCM resampling, WAV recording boost, call history matching, and screening filters (`:voice-ai-core:testDebugUnitTest` + `:app:testDebugUnitTest`).
