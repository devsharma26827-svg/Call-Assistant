# AI Call Assistant (`com.callassistant.ai`)

An **AI-powered Android Dialer & Two-Way Voice Call Assistant** built for **unrooted Android 10–15 devices** (`minSdk 29`, `targetSdk 35`). After a configurable ring delay (`7s` default), it automatically answers incoming calls silently (zero speaker noise in meetings), speaks to the caller in **natural human Hinglish/English** directly over the cellular uplink via **Shizuku (`UID 2000`)**, listens to the caller's live voice (`RX`), lets you guide or take over mid-call via a **Liquid Glass Dynamic-Island overlay + Whisper Box**, and saves **chat-style transcripts + two-way `.wav` call recordings** inside Recents and Contact Profiles.

---

## Direct APK Download

| Artifact | Target | Size | Download |
|---|---|---|---|
| **AI Call Assistant v1.0.0-phase4 (Debug/Dev)** | Android 10–15 (`arm64` / universal) | ~32.3 MB | [**Download `CallAssistant-latest.apk`**](./releases/CallAssistant-latest.apk) |

> **Direct GitHub Download Tip:** On GitHub, click [**`releases/CallAssistant-latest.apk`**](./releases/CallAssistant-latest.apk) and choose **View raw** / download button to pull the APK directly to your Android phone. Tagging a release (`git tag v1.0.0 && git push --tags`) also publishes an automated GitHub Release via [`.github/workflows/android-ci.yml`](./.github/workflows/android-ci.yml).

---

## Key Features

### Phase 1–2: Native Dialer & Liquid Glass Call UX
- **Official Android Telecom Roles:** Implements `CallScreeningService` (`ROLE_CALL_SCREENING`) and `InCallService` (`ROLE_DIALER`) with native Call/Speaker/Bluetooth/Mute controls via `CallEndpoint` on Android 14/15.
- **Warm Obsidian & Champagne Amber Gold UI:** Smooth swipeable `Recents`, `Contacts` (full CRUD, gallery photos, favorites, blocklist, long-press action menu), and large T9 predictive `Keypad`.
- **Dynamic-Island Handover Overlay:** Floating `SYSTEM_ALERT_WINDOW` capsule showing real-time **Caller / AI chat bubbles**, a single animated **`Handover to AI` / `Take Over Call`** pill, and a private **Whisper Message Box** to steer what AI says next.

### Phase 3–4: Silent Direct-Call Voice AI (`SHIZUKU_TELEPHONY` & Cloud Bridge)
- **Zero-Root Cellular Uplink Injection (`TX`):** Spawns a `UID 2000` `app_process` binary-pipe daemon (`ShizukuCallAudioDaemon`) via Shizuku `IShizukuService.newProcess` using `USAGE_CALL_ASSISTANT -> AUDIO_DEVICE_OUT_TELEPHONY_TX` (`routedType = 18`) — caller hears AI clearly while your phone speaker stays silent.
- **Verified Two-Way Caller Capture (`RX`):** Binds `AudioRecord` (`VOICE_CALL` Mono/Stereo + multi-source automatic fallback) with explicit `com.android.shell` `AttributionSource(2000)`, adaptive VAD (`520ms` trailing pause), and up to `12x` speech gain normalization before sending to **Deepgram `nova-3` STT**.
- **Natural Human Neural Voice Pipeline:**
  1. Optional local **Kokoro TTS** (`KOKORO_TTS_URL`, auto-skipped when unreachable)
  2. **Microsoft Edge Neural TTS** (`hi-IN-SwaraNeural` for Hinglish/Hindi, `en-IN-NeerjaExpressiveNeural` for English — ₹0 cost, zero API key, decoded in-memory via `MediaExtractor` + `MediaCodec`)
  3. **Deepgram Aura-2 TTS** (`aura-2-andromeda-en` 48kHz WAV backup)
  4. Device `TextToSpeech` offline fallback
- **Instant Ring Pre-Warming & Owner Personalization:** Pre-synthesizes your greeting during the 7-second ring for immediate speech at pickup, and uses configurable `ownerName` (`Dev Sir` default) across greetings, LLM replies, and Whisper prompts.
- **3-Key Gemini Rotation + Groq Failover:** Rotates `GEMINI_API_KEY_1 -> #2 -> #3` (`gemini-2.5-flash`, `thinkingBudget = 0`) on HTTP `429` limits and fails over automatically to **Groq** (`qwen3.8-27b`, `gpt-oss-20b`, `llama-3.1-8b-instant`) or offline responses.

### Call History Replay & Two-Way Audio Recording
- **Recents & Contact Profile Chat View:** Tap any call in `Recents` or any date entry inside `Contact Profile -> Call History` to view the full **chat-bubble transcript** (`Caller` left, `AI` right amber, `Whisper` centered).
- **Two-Way `.wav` Voice Recorder (`CallAudioRecorder`):** Mixes AI speech (`TX`) and clarity-boosted caller speech (`RX`, adaptive `1.2x–4.2x` normalization) into local `16kHz` Mono `.wav` recordings with a built-in **Play / Pause + Seekbar** player right below the chat transcript.

---

## System Architecture

```mermaid
flowchart LR
    Call["Incoming Cellular Call"] --> CS["AssistantCallScreeningService (ROLE_CALL_SCREENING)"]
    Call --> ICS["AssistantInCallService (ROLE_DIALER • 7s Timer)"]
    ICS --> Overlay["Dynamic-Island Overlay + Whisper Box"]
    ICS --> Engine["VoiceAssistantEngine"]
    Engine -->|"TX 48kHz PCM"| Pipe["Shizuku UID 2000 Pipe Daemon"]
    Pipe -->|"USAGE_CALL_ASSISTANT"| ModTX["Telephony Tx Uplink (Caller Hears AI)"]
    ModRX["VOICE_CALL Downlink (Caller Speaks)"] --> Pipe
    Pipe -->|"RX 16kHz PCM + Gain Boost"| STT["Deepgram Nova-3 STT"]
    STT --> LLM["Gemini 2.5 Flash (3-Key Rotation) / Groq"]
    LLM --> TTS["Edge Neural TTS (Swara / Neerja) -> 48kHz PCM"]
    TTS --> Pipe
    Engine --> Rec["CallAudioRecorder (.wav) + CallSummaryRepository"]
```

---

## Active Credentials & Setup Modes

### 1. Direct Shizuku Mode (`SHIZUKU_TELEPHONY` — Default, Zero Server Needed)
Running directly on your Android phone requires **only API keys entered in Settings (or pushed via ADB)** — no laptop or Python server needed:

| Credential / Component | Status in Shizuku Mode | Role |
|---|---|---|
| `DEEPGRAM_API_KEY` | **Required** | Converts live caller audio to Hinglish/English text (`nova-3`) + Aura-2 TTS backup. |
| `GEMINI_API_KEY_1..3` | **Required (Primary)** | AI reply brain, Whisper phrasing, and post-call summary generation with 429 rotation. |
| `GROQ_API_KEY` | **Recommended** | Fast failover LLM if all 3 Gemini keys hit quota limits. |
| **Microsoft Edge Neural TTS** | **Active (Free, No Key)** | Generates natural human Hinglish/English speech natively inside the app. |
| **Shizuku App (`UID 2000`)** | **Required (Free, No Key)** | Unlocks direct `TELEPHONY_TX` + `VOICE_CALL` RX routing without root. |

### 2. Optional Cloud VoIP Bridge Mode (`SILENT_VOIP_BRIDGE`)
Only needed if you want carrier **Conditional Call Forwarding (`*61*`)** instead of Shizuku:
- Uses `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET` with [`voice-agent/`](./voice-agent/README.md) and [`voip-bridge/`](./voip-bridge/package.json).
- `KOKORO_TTS_URL` (`http://localhost:8880`) is optional for self-hosted offline TTS.

---

## Setup on Any Android Phone (New Device Guide)

1. **Install APK:** Install [`CallAssistant-latest.apk`](./releases/CallAssistant-latest.apk) on an Android 10–15 device.
2. **Install & Start Shizuku (Required once per reboot for direct telephony audio):**
   - Install **Shizuku** (`moe.shizuku.privileged.api`) from Google Play.
   - Enable **Developer Options -> Wireless Debugging**, pair Shizuku, and start it (`Shizuku is running`). You may turn Wireless Debugging back off after Shizuku starts.
3. **Grant App Roles & Permissions:**
   - Open **AI Call Assistant -> Settings** (`gear icon`):
     - Activate **`ROLE_CALL_SCREENING`** (Caller ID & Spam) and **`ROLE_DIALER`** (Default Phone App).
     - Grant Runtime Permissions (**Phone State, Call Log, Contacts, Microphone, Notifications**) and **Display over other apps** (`SYSTEM_ALERT_WINDOW`).
     - Tap **Grant Shizuku Telephony Access** -> select **Allow all the time**. Wait for `Shizuku UID 2000 Ready` (`routedType=18`).
4. **Add API Keys & Owner Name:**
   - Open **Settings -> Your Name / Title** (default `Dev Sir`), then open **API & Keys Control Center** and add your **Deepgram** + **Gemini** (+ optional **Groq**) keys.

> **What happens if Shizuku is stopped or uninstalled?**
> Normal Dialer UI (`Recents`, `Contacts`, `Keypad`), Call Screening, 7-second auto-pickup, and previously saved Transcripts/Recordings still work, **but direct silent Cellular TX & two-way Caller RX capture pause** until Shizuku is running again (or you switch to `SILENT_VOIP_BRIDGE`).

---

## Project Structure

```text
.
├── app/                         # Android Jetpack Compose app, Telecom services, Shizuku daemon & recorder
├── voice-ai-core/               # Reusable Kotlin voice stack (Edge Neural, Deepgram, Gemini rotation, PCM resampling)
├── voice-agent/                 # Optional Python LiveKit + SIP AI agent + local .env.example template
├── voip-bridge/                 # Optional Node.js WebSocket relay for Phase 4 Carrier CCF bridge
├── docs/
│   ├── REQUIREMENTS.md          # Detailed functional, system & credential requirements
│   ├── ARCHITECTURE_AND_LIMITATIONS.md
│   ├── FREE_VOIP_CALLER_AI_GUIDE.md
│   └── PHASE4_VOIP_BRIDGE.md
├── releases/
│   └── CallAssistant-latest.apk # Direct downloadable Android APK
├── SECURITY.md                  # Security posture, SELinux/non-root details & production caveats
├── CONTRIBUTING.md              # Contribution & local build/test rules
└── CHANGELOG.md                 # Development milestones & release notes
```

---

## Build & Verify From Source

Prerequisites: **JDK 17+**, **Android SDK (`compileSdk 36`, `minSdk 29`)**.

```bash
# Run all unit tests across :voice-ai-core and :app, then build Debug APK
./gradlew :voice-ai-core:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

Optional LiveKit / Bridge sidecars:
- Python Voice Agent: see [`voice-agent/README.md`](./voice-agent/README.md) (copy `voice-agent/.env.example` to `voice-agent/.env`).
- Node.js VoIP Relay: `cd voip-bridge && npm install && npm start`.

---

## Security & Privacy Summary

- Verified on unrooted Android 15 (`TECNO KM8`: `SELinux Enforcing`, `flash.locked = 1`, `verifiedbootstate = green`).
- Enforces `android:allowBackup="false"` and strict TLS via [`network_security_config.xml`](./app/src/main/res/xml/network_security_config.xml).
- See [**`SECURITY.md`**](./SECURITY.md) for pre-Play-Store production hardening notes (migrating debug `SharedPreferences` to `EncryptedSharedPreferences` + non-debuggable release signing).

---

## License & Ownership

**Proprietary Source-Available & Non-Modification License** — **Copyright © 2026 Dev Sharma. All Rights Reserved.**

- **Original Author:** Dev Sharma (attribution must always remain intact).
- **Allowed:** Viewing source and running unmodified builds/APK for personal non-commercial testing.
- **Not Allowed:** Modifying the code, creating derivative works, rebranding, or redistributing/selling without Dev Sharma's prior written permission.

See [`LICENSE`](./LICENSE) and [`NOTICE`](./NOTICE) for exact terms.
#   C a l l - A s s i s t a n t  
 