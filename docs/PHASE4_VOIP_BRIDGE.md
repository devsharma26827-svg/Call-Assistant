# Phase 4: True Silent Two-Way Caller Audio (VoIP / Carrier CCF Bridge)

## Why Carrier Audio Didn't Reach the Caller on Speakerphone-Only Mode
On unrooted **Android 15** devices (`TECNO KM8`, Jio/Airtel VoLTE):
1. Apps—including the Default Dialer (`ROLE_DIALER` / `InCallService`)—cannot inject app audio (`TextToSpeech` / `AudioTrack`) into the modem's cellular TX uplink stream.
2. Switching to **Speakerphone** plays TTS locally on your phone's loudspeaker (undesirable in meetings/public), and modem Acoustic Echo Cancellation (AEC) suppresses much of that loudspeaker playback from leaking to the caller.

## How Phase 4 Fixes Both Problems
1. **Default Quiet Mode (`Private / No Speaker`):**
   - Prevents unexpected loudspeaker activation during auto-pickup or AI handover in public places.
   - Uses earpiece or connected Bluetooth/wired headset + active user mic restore on `Take from AI`.
2. **Production Two-Way Silent Mode (`VoIP Bridge (Silent)` + Carrier Conditional Call Forwarding):**
   - Uses standard GSM Conditional Call Forwarding (`**61*<AI_DID_NUMBER>*11*5#` / cleared with `##002#` via `CarrierForwardingManager`) — the same mechanism used by **Equal AI**.
   - Incoming unanswered calls route inside the carrier network directly to your VoIP/SIP AI trunk (see `voip-bridge/server.js`), so:
     - **0 dB speaker noise** on your phone.
     - Caller hears HD AI voice directly on the cellular call.
     - Live transcripts, **Whisper Message Box** instructions (`WHISPER` frames), and **Take from AI / Handover to AI** sync in real time over `VoipBridgeClient` WebSocket (`ws://` / `wss://`).
