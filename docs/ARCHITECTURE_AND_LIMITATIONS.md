# AI Call Assistant — Architecture & Android 15 Limitations Research

## 1. Reference App Deep Research: Equal AI & Truecaller AI Assistant

Before building, we analyzed how existing Play Store AI call assistants (**Equal AI**, **Truecaller AI Assistant**) handle incoming cellular calls on modern Android (Android 10–15) without root access:

### How Equal AI Works in Production
1. **System Role (`ROLE_CALL_SCREENING` + `CallScreeningService`):**
   - Equal AI registers as the device's default **Caller ID & Spam App** via `RoleManager.ROLE_CALL_SCREENING`.
   - `CallScreeningService.onScreenCall(Call.Details)` triggers immediately on incoming calls before/during ringing, letting the app identify the number, check spam/contacts, silence or screen the call, and display a caller-ID overlay (`SYSTEM_ALERT_WINDOW`).
2. **How Equal AI Overcomes Cellular Audio Capture & TTS Injection Blocks:**
   - On unrooted Android 10–15 devices, **Conditional Call Forwarding (CCF)** at the carrier level (`*61*`, `*62*`, `*67*`, cleared with `##002#`) routes unanswered, declined, or busy cellular calls to a cloud telephony/SIP/WebRTC AI bridge.
   - Why? Because Android's `AudioRecord` with `MediaRecorder.AudioSource.VOICE_CALL` and `CAPTURE_AUDIO_OUTPUT` are restricted to **signature/privileged OEM system apps** — even holding `RoleManager.ROLE_DIALER` (`InCallService`) does **not** grant raw cellular uplink/downlink PCM access or direct cellular audio injection on unrooted Android 15 devices.

### How `InCallService` (`ROLE_DIALER`) Fits In
- Becoming the **Default Phone / Dialer App** (`RoleManager.ROLE_DIALER`) activates `InCallService`, giving the app full authority over:
  - Native incoming/ongoing call UI and call lifecycle (`Call.answer()`, `Call.disconnect()`, `Call.hold()`, `Call.conference()`).
  - Modern Android 14/15 audio routing via `CallEndpoint` (`TYPE_EARPIECE`, `TYPE_SPEAKER`, `TYPE_BLUETOOTH`, `TYPE_WIRED_HEADSET`) and mute control.
  - Launching `SYSTEM_ALERT_WINDOW` floating overlays cleanly during calls.
- **Eligibility Rule:** Android's `RoleManager` only grants `ROLE_DIALER` if the app declares both an `ACTION_DIAL` activity and an exported `InCallService` (whose `onBind()` must never return `null`).

---

## 2. Android 15 Limitations & Mitigation Matrix

| Android 15 Restriction | Impact | Architectural Mitigation in This Project |
|---|---|---|
| **Background Audio Capture Block** (`VOICE_CALL` / `CAPTURE_AUDIO_OUTPUT` restricted to privileged system apps) | Normal third-party apps cannot capture carrier call downlink via `AudioRecord(VOICE_CALL)` | **Dual-Transport Design (Phase 3/4):** Pluggable `CallAudioTransport` supporting (a) Carrier Conditional Call Forwarding / SIP-WebRTC bridge (production Equal AI pattern) and (b) `InCallService` Speakerphone/VoIP `VOICE_COMMUNICATION` + AEC fallback for local/device-only mode. |
| **Audio Injection Restriction** (no public API to inject `AudioTrack` PCM directly into cellular uplink) | Caller cannot hear local TTS unless routed via carrier bridge or acoustic path | Handled at the `CallAudioTransport` boundary: SIP/WebRTC bridge injects TTS directly into the telecom media stream in cloud mode; speakerphone + AEC acoustic path handles local demo/fallback mode. |
| **Aggressive Battery & FGS Limits** (`FOREGROUND_SERVICE_PHONE_CALL`, Doze, background kills) | 7-second pickup timer and background call services can be killed | `CallScreeningService` & `InCallService` are system-bound by Telecom; active call sessions use `foregroundServiceType="phoneCall"` with `FOREGROUND_SERVICE_PHONE_CALL`, plus user-approved `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` onboarding in Phase 1. |
| **Deprecated `CallAudioState` Routing** | `setAudioRoute()` is deprecated in API 34/35 | Use `CallEndpoint` APIs (`getCurrentCallEndpoint()`, `requestCallEndpointChange()`) on API 34+ with `CallAudioState` fallback on API 29–33. |

---

## 3. Phased Execution Plan

- **Phase 1 (Current — Permissions & Call Detection):**
  - Full `AndroidManifest.xml` permissions (`READ_PHONE_STATE`, `READ_CALL_LOG`, `READ_CONTACTS`, `CALL_PHONE`, `ANSWER_PHONE_CALLS`, `MANAGE_OWN_CALLS`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE_PHONE_CALL`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`).
  - `RoleManager` onboarding for `ROLE_CALL_SCREENING` and `ROLE_DIALER` (with `ACTION_DIAL` + valid `InCallService` binding).
  - `AssistantCallScreeningService` logging incoming numbers and call alerts cleanly to Logcat (`CallAssistantScreening`) and persisting live detection history with zero security errors.
- **Phase 2:** Full `AssistantInCallService` custom call UI + `SYSTEM_ALERT_WINDOW` floating overlay with live transcript feed, `"Take from AI"` and `"Handover to AI"` buttons.
- **Phase 3:** 7-second auto-answer timer, STT -> Multi-LLM (Gemini / Groq / Offline fallback) -> TTS voice pipeline.
- **Phase 4:** Live `"Take from AI"` / `"Handover to AI"` audio routing switch, Whisper Message Box prompt injection, and Room call log/summary/spam/reminder storage.
