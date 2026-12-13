<div align="center">

# AI Call Assistant

**Silent Two-Way AI Voice Call Assistant & Liquid Glass Dialer for Unrooted Android 10–15**

[![Android](https://img.shields.io/badge/Android-10--15_(API_29--35)-3DDC84?style=flat-square&logo=android&logoColor=white)](./app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](./gradle/libs.versions.toml)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack_Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](./app/src/main/java/com/callassistant/ai/ui)
[![Shizuku](https://img.shields.io/badge/Telephony_Audio-Shizuku_UID_2000_(No_Root)-F59E0B?style=flat-square)](./app/src/main/java/com/callassistant/ai/shizuku)
[![License](https://img.shields.io/badge/License-Proprietary_(Dev_Sharma)-EF4444?style=flat-square)](./LICENSE)

<br/>

[![Direct Download APK](https://img.shields.io/badge/Download_APK-v1.0.0--phase4_(32.3_MB)-22C55E?style=for-the-badge&logo=android&logoColor=white)](https://github.com/devsharma26827-svg/Call-Assistant/raw/main/releases/CallAssistant-latest.apk)

[Features](#features) • [Architecture](#architecture) • [Quick Setup](#quick-setup) • [Credentials](#active-credentials) • [Build](#build-from-source) • [Security](#security)

</div>

---

## Overview

**AI Call Assistant** (`com.callassistant.ai`) replaces the stock dialer on unrooted Android phones. When an incoming call goes unanswered for `7s`, it silently answers in **zero-speaker mode**, talks naturally with the caller in **Hinglish / English**, streams live chat bubbles on screen with **Whisper guidance**, and saves the full **chat transcript + two-way voice recording** right inside `Recents` and `Contact Profile`.

---

## Direct APK Download

- **Latest Build (`v1.0.0-phase4`):** [**Click Here for Direct `.apk` Download (32.3 MB)**](https://github.com/devsharma26827-svg/Call-Assistant/raw/main/releases/CallAssistant-latest.apk)
- **Repository Artifact:** [`releases/CallAssistant-latest.apk`](./releases/CallAssistant-latest.apk)
- **CI Releases:** Every `v*` git tag builds & attaches an APK automatically via [Android CI](./.github/workflows/android-ci.yml).

---

## Features

### Smart Call Handling & Silent Audio
| Feature | What It Does |
|---|---|
| **7s Auto-Pickup** | Rings normally for `3–14s` (`7s` default), then switches to AI Assistant mode automatically. |
| **Zero-Speaker Shizuku TX** | Injects AI voice into `AUDIO_DEVICE_OUT_TELEPHONY_TX` via Shizuku `UID 2000` — zero meeting noise. |
| **Two-Way Caller RX** | Captures live `VOICE_CALL` downlink with `com.android.shell` attribution + up to `12x` clarity gain. |
| **Natural Neural Voice** | Free **Edge Neural TTS** (`SwaraNeural` / `NeerjaExpressiveNeural`) + **Deepgram Aura-2** fallback + `7s`-ring pre-warming. |
| **Owner Personalization** | Refers to you by configurable `ownerName` (`Dev Sir` default) across greetings, LLM turns, and Whispers. |

### Dialer UX, Live Overlay & Replay
| Feature | What It Does |
|---|---|
| **Liquid Glass Dialer** | Obsidian & Amber Gold UI with swipeable `Recents`, `Contacts` (CRUD + photos), and T9 `Keypad`. |
| **Dynamic-Island Overlay** | Live Caller/AI bubbles, 1-tap `Take Over Call` / `Handover to AI`, and private **Whisper Box**. |
| **Chat Transcript Replay** | Tap any call in `Recents` or `Contact Profile` to read full turn-by-turn message bubbles. |
| **Two-Way `.wav` Player** | Records balanced AI + clarity-boosted Caller speech locally with Play/Pause + Seekbar playback. |

---

## Architecture

```mermaid
flowchart LR
    Call["Incoming Call"] --> Telecom["CallScreening + InCallService (7s Timer)"]
    Telecom --> Overlay["Dynamic-Island Overlay + Whisper Box"]
    Telecom --> Engine["VoiceAssistantEngine"]
    Engine -->|"48kHz TX PCM"| Daemon["Shizuku UID 2000 Daemon"]
    Daemon -->|"TELEPHONY_TX"| Uplink["Caller Hears AI"]
    Downlink["Caller Speaks (VOICE_CALL RX)"] --> Daemon
    Daemon -->|"16kHz PCM + Gain Boost"| STT["Deepgram Nova-3 STT"]
    STT --> LLM["Gemini 2.5 Flash (3 Keys) / Groq"]
    LLM --> TTS["Edge Neural TTS -> 48kHz PCM"]
    TTS --> Daemon
    Engine --> Recorder["CallAudioRecorder (.wav) + Recents Chat"]
```

---

## Quick Setup

1. **Install APK:** Download and install [`CallAssistant-latest.apk`](https://github.com/devsharma26827-svg/Call-Assistant/raw/main/releases/CallAssistant-latest.apk) on Android `10–15`.
2. **Start Shizuku:** Install **Shizuku** from Google Play, enable **Wireless Debugging** once to start Shizuku, then turn Wireless Debugging off if desired.
3. **Grant Roles & Permissions:** Inside **Settings (`⚙`)**, enable:
   - `ROLE_CALL_SCREENING` & `ROLE_DIALER`
   - `Microphone`, `Phone`, `Call Log`, `Contacts`, and `Display over other apps`
   - **Grant Shizuku Telephony Access** -> select **Allow all the time** (`Shizuku UID 2000 Ready`)
4. **Configure Keys & Name:** Open **Settings -> API & Keys Control Center**, set your `Your Name / Title` (`Dev Sir`), and add your keys.

> **If Shizuku is stopped or uninstalled:** Standard Dialer (`Recents`, `Contacts`, `Keypad`), Call Screening, and saved Transcripts/Recordings keep working; live direct Cellular TX/RX pauses until Shizuku runs again (or you switch to `SILENT_VOIP_BRIDGE`).

---

## Active Credentials

| Key / Service | Required in `SHIZUKU_TELEPHONY`? | Used For |
|---|---|---|
| `DEEPGRAM_API_KEY` | **Required** | Real-time Caller Speech-to-Text (`nova-3`) + Aura-2 backup TTS. |
| `GEMINI_API_KEY_1..3` | **Required** | Primary `gemini-2.5-flash` replies, Whisper phrasing & summaries (429 rotation). |
| `GROQ_API_KEY` | **Recommended** | Automatic failover LLM (`qwen3.8-27b`, `gpt-oss-20b`, `llama-3.1-8b-instant`). |
| **Edge Neural TTS** | **Active (`₹0`, No Key)** | Built-in natural Indian Hinglish/English neural voice synthesis. |
| `LIVEKIT_URL` / `KEY` / `SECRET` | Bridge Mode Only | Required only for optional Phase 4 Cloud SIP forwarding (`voice-agent/`). |
| `KOKORO_TTS_URL` | Optional | Local self-hosted TTS (`http://localhost:8880`); auto-skipped when offline. |

---

## Build From Source

```bash
./gradlew :voice-ai-core:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

<details>
<summary><strong>Repository Structure & Documentation</strong></summary>

| Path | Description |
|---|---|
| [`app/`](./app) | Android Compose UI, Telecom services, Shizuku UID 2000 bridge & `.wav` recorder |
| [`voice-ai-core/`](./voice-ai-core) | Pure Kotlin STT/TTS clients, `EdgeSecMsGec`, Gemini rotation & PCM resampler |
| [`voice-agent/`](./voice-agent/README.md) | Optional Python LiveKit Cloud SIP worker + `.env.example` |
| [`voip-bridge/`](./voip-bridge/package.json) | Optional Node.js WebSocket relay for `*61*` Carrier CCF |
| [`docs/REQUIREMENTS.md`](./docs/REQUIREMENTS.md) | Full hardware, Android 15 permissions, API & phase requirements |
| [`docs/ARCHITECTURE_AND_LIMITATIONS.md`](./docs/ARCHITECTURE_AND_LIMITATIONS.md) | Android 15 cellular audio constraints & architectural notes |
| [`CHANGELOG.md`](./CHANGELOG.md) | Release milestones & Phase 1–4 changelog |

</details>

---

## Security

- **Non-Root & SELinux Safe:** Tested on unrooted Android 15 (`TECNO KM8`, `SELinux Enforcing`, `flash.locked = 1`).
- **Hardened Manifest:** Uses `android:allowBackup="false"` and strict TLS [`network_security_config.xml`](./app/src/main/res/xml/network_security_config.xml).
- **Full Audit & Caveats:** See [`SECURITY.md`](./SECURITY.md) (never commit `.env`; release builds should use `EncryptedSharedPreferences`).

---

## License

**Proprietary Source-Available & Non-Modification License** — **Copyright © 2026 Dev Sharma. All Rights Reserved.**

- Viewing source & running unmodified builds/APK for personal testing is permitted with **`Dev Sharma`** attribution kept intact.
- Modifying code, creating derivative works, rebranding, or commercial redistribution requires Dev Sharma's written permission. See [`LICENSE`](./LICENSE) & [`NOTICE`](./NOTICE).
