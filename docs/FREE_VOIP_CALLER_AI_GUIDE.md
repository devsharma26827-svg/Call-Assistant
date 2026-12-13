# Free-of-Cost Direct Caller AI Voice Guide (Android 15 + VoIP Bridge)

## Why Direct On-Phone Injection Into a SIM Call Isn't Possible Without a Bridge
Android 15 enforces strict baseband audio isolation:
- Third-party apps (even Default Dialer `InCallService` / `ROLE_DIALER`) **cannot** inject `TextToSpeech` or raw PCM audio directly into an active cellular SIM uplink stream, nor capture cellular downlink directly (`VOICE_CALL` is restricted to OEM system apps).
- Any local TTS played while you keep `Private (No Speaker)` ON is muted on your phone so **you do not hear AI audio or echo**.

---

## Free-of-Cost Options So Callers Directly Hear Your AI (with 0 Noise on Your Phone)

### Option 1: **LiveKit Cloud Free Tier (1,000 Agent Minutes / Month Free + Free Phone Number)**
1. Create a free account at **LiveKit Cloud** (`cloud.livekit.io` — includes **1,000 free AI agent minutes/month** + built-in SIP + free US phone number).
2. Connect your existing free LLM API key (**Google Gemini Flash Free Tier** or **Groq Free Tier**).
3. Deploy our open-source `voip-bridge/server.js` (or LiveKit's Python/Node Agent worker) with your WebSocket URL (`wss://...`) inside the app's **Settings -> Phase 4: VoIP Bridge Sync**.
4. In Carrier Conditional Forwarding (**`*61*<AI_Number>#`**, cleared with **`##002#`**) or via carrier portal:
   - When you don't pick up for 7 seconds, the caller connects directly to the AI voice agent.
   - Your phone stays completely silent (0 dB), zero echo, and live chat bubbles + **Whisper** instructions appear on your floating overlay.

> **India (+91) Carrier Note:** Under TRAI/DoT rules, zero-KYC free `+91` virtual PSTN DIDs do not exist in India, and Indian SIM conditional call forwarding to international (+1 US) numbers may fail or incur ISD charges. For free India testing:
> - Use **LiveKit / Plivo / Telnyx Free Trial Credits** or a free local SIP softphone (`Linphone` / `Zoiper` / `SIP URI`) with Asterisk/LiveKit, **OR**
> - Select **`Speakerphone Demo`** in Settings (now uses `STREAM_MUSIC` to bypass far-end AEC reference cancellation) if testing aloud on a desk with two phones side by side.
