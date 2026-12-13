# Standalone LiveKit + Gemini Rotation + Groq + Deepgram + Kokoro Agent

This service powers caller-facing studio-clear AI voice while keeping your Android phone silent (0 echo, 0 noise) with live chat bubbles and Whisper prompts in the Floating Overlay.

## Pipeline Components
1. **LiveKit (`livekit-agents`):** Handles WebRTC & SIP telephony rooms (1,000 agent minutes/month free on LiveKit Cloud).
2. **Deepgram (`nova-2`):** Real-time Caller Speech-to-Text ($200 free credits).
3. **Gemini 3-Key Rotation -> Groq Fallback:** Automatically rotates `Key #1 -> Key #2 -> Key #3` on HTTP 429 rate limits and fails over to Groq Llama-3.1 when all 3 keys are limited.
4. **Kokoro-82M Offline TTS:** Set `KOKORO_TTS_URL` (e.g. `http://localhost:8880`) for 100% free open-source natural speech.

## Quick Start
```bash
cd voice-agent
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
copy .env.example .env
# Fill keys in .env
python agent.py dev
```
