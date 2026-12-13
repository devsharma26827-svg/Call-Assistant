# Changelog

All notable changes and development phases for **AI Call Assistant** are documented here.

## [1.0.0-phase4] — 2026-12-13

### Phase 4 & Hardware Direct-Call Audio Milestones
- **Two-Way Shizuku Telephony (`UID 2000`) Audio Engine:**
  - Direct PCM TX injection (`USAGE_CALL_ASSISTANT` -> `AUDIO_DEVICE_OUT_TELEPHONY_TX`) via `ShizukuCallAudioDaemon` stdin/stdout pipe (zero phone speaker noise in meetings).
  - Resolved Android 15 `AppOps` / `AttributionSource` blocking (`recState=1`) on `AudioRecord` using `com.android.shell` `ContextWrapper`, enabling live `VOICE_CALL` RX capture (`16kHz` Mono/Stereo + multi-source automatic fallback) and adaptive auto-gain normalization before Deepgram `nova-3` STT.
- **Natural Human Hinglish & English Voice Stack:**
  - Added pure-Kotlin `EdgeNeuralTtsClient` + `EdgeSecMsGec` v2 (`hi-IN-SwaraNeural` / `en-IN-NeerjaExpressiveNeural`) with in-memory `AndroidAudioDecoder` (`MediaExtractor` + `MediaCodec`) and 48kHz clickless resampling (`Pcm48kResampler`).
  - Added `DeepgramTtsClient` (`aura-2-andromeda-en`) fallback and background 7-second-ring greeting pre-warming.
  - Added configurable `ownerName` (default `Dev Sir`) across greeting, Gemini/Groq prompts, and offline/Whisper responses.
- **Chat Transcripts & Two-Way Voice Recording Player:**
  - Removed summary clutter from Settings and added unified `CallConversationDetailScreen` accessible directly from **Recents** and **Contact Profile -> Call History**.
  - Added `CallAudioRecorder` saving balanced two-way `16kHz` Mono `.wav` recordings (adaptive speech clarity boost for quiet caller downlink) with built-in Play/Pause + Seekbar playback.
- **Low-Latency & Security Hardening:**
  - Reduced turn latency (520ms VAD tail, 90ms post-TTS listen restart, multi-buffer `MediaCodec` draining, 8–15 word concise prompts, `thinkingBudget = 0`, 60s unavailable-Kokoro skip cache).
  - Hardened manifest (`allowBackup="false"`, `network_security_config.xml` forcing HTTPS/WSS outside `localhost`).

### Phases 1–3 Foundations
- **Phase 1:** `RoleManager` onboarding (`ROLE_CALL_SCREENING`, `ROLE_DIALER`), Android 15 Telecom & runtime permissions, `CallScreeningService` caller identification & event log.
- **Phase 2:** iOS / ColorOS-inspired Warm Obsidian & Champagne Amber Gold Liquid Glass UI (`Recents`, `Contacts` with CRUD + photos + action menu, T9 `Keypad`), full-screen `IncomingCallActivity`, and Dynamic-Island-style `SYSTEM_ALERT_WINDOW` live takeover overlay.
- **Phase 3:** 7-second all-caller auto-pickup timer, multi-key Gemini 2.5 Flash rotation (`Key #1 -> #2 -> #3`), Groq failover, Deepgram STT, live Whisper Message Box, and JSON call summary persistence.
- **Optional Phase 4 Cloud Bridge:** Added `voice-agent/` (Python LiveKit + SIP agent) and `voip-bridge/` (Node.js WebSocket relay) + GSM Conditional Call Forwarding helpers (`*61*` / `##002#`).
