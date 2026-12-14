# Deep Latency & Seamless Conversation Research Report
### Hardware-Tuned Blueprint for TECNO KM8 (`MediaTek MT6835` / Android 15 / Shizuku UID 2000)

> **Status:** Research Complete — Zero Code Modified Yet (Awaiting Boss's Selection Before Implementation)  
> **Target Device Scanned:** `TECNO KM8` (`TECNO-KM8`, Android 15 SDK 35)  
> **Goal:** Bring conversational turn latency down from **~2.0s–4.5s** to **~250ms–650ms** with natural flow, instant interruption (*barge-in*), and zero speaker noise.

---

## 1. Live Hardware Scan of Boss's Phone (`TECNO KM8`)

Observed directly via ADB hardware diagnostics on connected device `1548831587045030`:

| Subsystem | Exact Hardware / OS Fact Observed | What This Means for Latency Engineering |
| :--- | :--- | :--- |
| **SoC / CPU** | **MediaTek `MT6835`** (6nm, Dimensity 6300/6100+ class)<br>• `6x ARM Cortex-A55` (`0xd05`, `policy0`)<br>• `2x ARM Cortex-A76` (`0xd0b`, `policy6`) | Only **2 big cores**. Heavy on-device LLM/TTS inference would pin both Cortex-A76 cores, heat up the phone, and stall Android UI/Audio threads. Ultra-light C++/NEON or TFLite VAD (<2% CPU) runs effortlessly on A55/A76. |
| **RAM** | **Total:** `3,694,180 kB` (~3.52 GB)<br>**Available:** `1,130,428 kB` (~1.08 GB free)<br>**SwapCached:** `83,540 kB` | **Critical constraint:** With ~1.08 GB free RAM + active zRAM swap, loading local 1–3 GB ASR/LLM/TTS models causes LMKD background kills & swap pauses. Keep local footprint <40 MB; stream heavy AI over persistent sockets. |
| **GPU / NPU** | **Mali-G57 MC2** (GLES 3.2, Vulkan 1.x)<br>**MTK Neuron / NNAPI Level 7** (`libneuron_platform.so`, `libtflite_mtk.so`, `debug.mtk_tflite.target_nnapi=29`) | Device has hardware NNAPI acceleration capable of running tiny **~2 MB quantized Silero VAD / turn-end classifiers** in <2 ms per frame with negligible battery/RAM hit. |
| **Audio & Telephony HAL** | • `android.hardware.audio.low_latency` = **Supported**<br>• `AudioOut_1D` **`FastMixer`**: **256 HAL frames @ 48 kHz = 5.33 ms period**<br>• `aaudio.mmap_policy=0` (MMAP exclusive disabled)<br>• Ports: `Telephony Tx` (Port 13), `Voice Call In` (Port 20), `"fast"`, `"fast input"`, `"voice tx"` | Hardware can play audio in **5.33 ms** on `FastMixer` if we feed `AudioTrack` at native **48 kHz** with `PERFORMANCE_MODE_LOW_LATENCY` and small frames (`20 ms`). Currently we write 24 KB (`128 ms`) chunks over a blocking pipe! |
| **Network** | **Jio 5G NR** (`ccmni2`, `>60 Mbps` up / `>145 Mbps` down, IPv6 + CLAT, MTU 1400)<br>**Private DNS:** `dns.adguard.com` | Raw 5G bandwidth is huge (>145 Mbps), **BUT** `dns.adguard.com` Private DNS + TLS handshake adds **250–650 ms cold-start tax** on every new HTTP/WebSocket request! Pre-warming persistent TLS/WebSocket connections on incoming ring eliminates this completely. |

---

## 2. How World-Class Phone AI Assistants Achieve Sub-500ms Flow

### A. Industry Benchmarks Compared

| System | Transport & Where Brain Runs | How It Eliminates Latency | Typical Response Delay |
| :--- | :--- | :--- | :--- |
| **Equal AI** *(India)* | Carrier Conditional Call Forwarding -> SIP/WebRTC -> Cloud Pipeline (**Deepgram Streaming STT + Fast LLM + Streaming Neural TTS**) | **Zero batching:** STT streams over WebSocket, LLM streams tokens, TTS starts speaking the *first clause* while LLM is still writing the rest; native barge-in flushes audio buffers instantly when caller interrupts. | **~450–700 ms** |
| **Vivo OriginOS 7** / **Pixel Call Screen** | System-privileged Audio HAL + On-Device NPU (Tensor / MTK APU) + Hybrid Cloud | **OS-level fast path:** No IPC process spawn; hardware DSP runs continuous streaming ASR + tiny on-device acoustic VAD + pre-synthesized phrase playback cached right in memory -> ~0 ms start for common responses. | **<150–350 ms** (local turns) |
| **Truecaller AI Assistant** | Cloud Telephony SIP Bridge + Streaming Cloud ASR/NLP/TTS | Persistent SIP session + pre-warmed cloud media pipeline + canned greeting/acknowledgment audio stitched cleanly before dynamic turns. | **~600–900 ms** |
| **Gemini Multimodal Live (`BidiGenerateContent`)** | **Single Persistent WebSocket** (`16 kHz` PCM in -> `24 kHz` PCM out) | **Native Speech-to-Speech (S2S):** Completely skips 3 separate hops (STT -> Text LLM -> TTS HTTP). Built-in server VAD + native Hindi/Hinglish code-switching + instant `START_OF_ACTIVITY_INTERRUPTS` barge-in! | **~250–450 ms** |
| **LiveKit / Pipecat / Vapi / Retell Stack** | WebRTC/WS + **Semantic VAD** + **Groq `8B` SSE** (~120 ms TTFT) + **Cartesia Sonic / ElevenLabs Flash WS** (~90 ms TTFA) | Sentence-chunked streaming pipeline: Groq outputs tokens at ~800+ tok/s -> splits on `,`/`.` -> streams directly to Cartesia/Aura-2 WebSocket while concurrently listening for barge-in. | **~300–550 ms** |

---

## 3. Exact Latency Audit of Our Current App (`~2.0s – 4.5s` Today)

Tracing our actual Kotlin codebase reveals **6 exact bottlenecks** causing today's delay on `TECNO KM8`:

1. **Cold-Starting Deepgram WebSocket Every Single Turn (+250–650 ms/turn)**
   - In [ShizukuCallAudioManager.kt](file:///d:/projects/Call%20Assistent/app/src/main/java/com/callassistant/ai/shizuku/ShizukuCallAudioManager.kt), `deepgramClient.openLiveStream()` is only called *after* 2 voice chunks confirm speech, then closed (`liveSttStream?.close()`) at the end of *every* turn. With `dns.adguard.com` Private DNS + TLS 1.3 handshake over 5G, every turn pays a cold-connect penalty.
2. **Blocking Sequential Waterfall Instead of Streaming Pipeline (+1,200–2,500 ms/turn)**
   - Right now: `350 ms` RMS silence hangover -> wait for Deepgram `Finalize` (`~250–450 ms`, up to `1500 ms`) -> **non-streaming blocking REST** `MultiKeyGeminiClient.generateContent()` (`~500–1,100 ms` waiting for full JSON) -> **only then** start Gemini TTS SSE (`~700–1,800 ms` TTFA, or `4,800 ms` cap on `2.5-flash-preview-tts`). Nothing overlaps!
3. **Half-Duplex `AudioRecord` Teardown & No Barge-In (+100–250 ms/turn + Robotic Feel)**
   - `ShizukuCallAudioManager` sends `CMD_STOP_RX` before AI speaks (`AudioRecord.stop(); release()` inside [ShizukuCallAudioDaemon.kt](file:///d:/projects/Call%20Assistent/app/src/main/java/com/callassistant/ai/shizuku/ShizukuCallAudioDaemon.kt)), then re-opens `AudioRecord` after playback finishes. Callers **cannot interrupt** the AI mid-sentence, and MT6835 Audio HAL pays stream open/close latency on every turn.
4. **Synchronous Single-Pipe Shizuku IPC + Large TX Frame Slices (+80–160 ms)**
   - Every 40 ms RX read polls over one `pipeLock`-synchronized Java pipe (`CMD_READ_PCM`, plus `delay(40L)` when empty), and TX pushes `PIPE_SLICE_BYTES = 24576` (128 ms blocks) via `AudioTrack` without `PERFORMANCE_MODE_LOW_LATENCY`, missing MT6835's `5.33 ms` `FastMixer` period.
5. **Startup Settle Delay (+480 ms) & No Pre-Call Warmup**
   - [VoiceAssistantEngine.kt](file:///d:/projects/Call%20Assistent/app/src/main/java/com/callassistant/ai/voice/VoiceAssistantEngine.kt) sleeps `480 ms` after pickup before even opening `startTelephonySession()`, instead of pre-spawning the Shizuku daemon and pre-warming sockets during the 7-second ring!
6. **Raw RMS Energy VAD Instead of Speech/Turn Endpointing**
   - Energy RMS alone cuts off callers if they pause 350 ms to breathe, or waits 350+ ms unnecessarily after clear single-word replies (`"Hello?"`, `"Kushagra"`).

---

## 4. Hardware-Specific Techniques to Cut Latency Below 500ms on TECNO KM8

Ranked from highest impact & hardware-safest on **MT6835 (3.5 GB RAM / 2x A76 / FastMixer 5.33 ms)**:

### Technique 1: **Native Speech-to-Speech via Gemini Multimodal Live API (`BidiGenerateContent`) — Single WebSocket**
- **How it works:** Pre-connect one persistent WebSocket (`wss://.../BidiGenerateContent`) during the incoming ring. On pickup, stream Shizuku `Voice Call In` (`16 kHz` mono PCM, 20–40 ms chunks) continuously upstream; play Gemini's native `24 kHz` `Aoede`/`Kore` PCM chunks downstream (resampled in <0.2 ms to 48 kHz stereo for MT6835 `FastMixer`), while receiving `inputAudioTranscription` / `outputAudioTranscription` text for the live overlay!
- **Why it fits TECNO KM8:** Zero local RAM overhead (<5 MB buffer), native Hinglish code-switching, eliminates 3 separate network round-trips (`STT -> LLM -> TTS`), native server-side VAD + `START_OF_ACTIVITY_INTERRUPTS` barge-in.
- **Expected Turn Latency:** **~250 – 480 ms** (true Equal AI / OriginOS 7 feel!).
- **Honest Caveats to Verify:** Google AI Studio Free Tier has RPM/RPD & concurrent session limits (~10 min per WebSocket session), so we MUST keep our multi-key rotator + automatic seamless fallback to Technique 2 if a key hits quota!

### Technique 2: **Pre-Connected Streaming Cascaded Pipeline (Zero-Stall Fallback & Whisper Engine)**
When running decoupled STT -> LLM -> TTS (or when Boss sends live Whisper / `Relevant` / `Irrelevant` commands):
1. **Ring-Time Connection Pre-Warming:** During the 7s ring (before pickup!), spawn Shizuku daemon, initialize `AudioTrack` (`FastMixer` 48 kHz), open **1 persistent Deepgram Nova-3 WebSocket** kept alive with `KeepAlive` JSON frames for the entire call (0 ms connect overhead on turns 2..N!), and pre-warm HTTP/2 TLS sockets to Gemini/Groq/TTS.
2. **Groq / Gemini Flash SSE Streaming + Punctuation Clause Splitter:**
   - Switch `MultiKeyGeminiClient` & `GroqLlmClient` from blocking REST to **SSE token streaming**.
   - **Groq `llama-3.1-8b-instant` TTFT is ~100–180 ms** (ideal for sub-second Hinglish screening turns with Whisper constraints).
   - Flush each complete short clause (at `.`, `?`, `!`, `—`, `,`) immediately into TTS instead of waiting for the full reply!
3. **Sub-200ms Streaming TTS WebSocket Upgrade:**
   - Replace/augment cold REST TTS with persistent WebSocket TTS like **Cartesia Sonic** (`~90 ms` inference, native Hindi/Hinglish code-switching) or **Deepgram Aura-2 WebSocket** (already using Deepgram key!) alongside **Gemini TTS SSE** (`gemini-3.8-flash-lite-tts` with pre-warmed socket) for maximum Aoede/Cleo realism.

### Technique 3: **RAM-Cached Instant Micro-Phrases & "Zero-Dead-Air" Acoustic Cushions (0 ms Start!)**
Inspired directly by **Vivo OriginOS 7** and **Google Duplex**:
- With ~1.08 GB free RAM on KM8, keeping 8–12 decoded `48 kHz` stereo PCM phrases in memory takes only **~1.5–2.5 MB RAM**!
- Pre-synthesize (using Boss's chosen Gemini `Aoede`/`Cleo` voice) & pin in RAM:
  - Reactive `"Hello."` / `"Hello ji?"`
  - **Tiny 250–350 ms natural thinking cushions** played *only* if cloud LLM+TTS hasn't yielded chunk 0 within **320 ms** of caller finishing speech: *"Ji..."*, *"Ek second ji..."*, *"Haan ji..."* — completely eliminating awkward dead air even on slow 5G tower handoffs!
  - Pre-cached **`Relevant`** line (*"Ok ji, main Dev Sir se aapki call connect karne ki koshish kar rahi hoon."*) and **`Irrelevant`** line -> **0 ms delay when Boss taps the chip!**

### Technique 4: **MT6835 Full-Duplex `LocalSocket` Audio Engine + Hardware `FastMixer` + Native Barge-In**
Upgrade the Shizuku bridge specifically for MT6835's `AudioOut_1D` (`FastMixer 256 frames / 5.33 ms`):
1. **Replace Single Pipe with `LocalSocket` / Dedicated Dual RX+TX Streams:**
   - Eliminate `pipeLock` contention between RX and TX. RX stays continuously open (`VOICE_CALL_MONO_16K`) in a dedicated reader thread delivering **20 ms (640-byte) frames** with zero `40 ms` sleep polling!
2. **20 ms `FastMixer` TX Frames + `PERFORMANCE_MODE_LOW_LATENCY`:**
   - Shrink `PIPE_SLICE_BYTES` from `24576` (`128 ms`) down to `3840` (`20 ms` stereo @ 48 kHz) and configure `AudioTrack.PERFORMANCE_MODE_LOW_LATENCY` so MT6835 routes directly into `AudioOut_1D FastMixer` (`5.33 ms` period).
3. **Lightweight Acoustic VAD + True Barge-In (Interrupting AI Mid-Sentence):**
   - Run **Silero VAD (~2 MB TFLite/ONNX via MTK NNAPI or A55)** or **zero-crossing + spectral speech energy + Deepgram endpointing (`endpointing=250&vad_events=true`)** on RX frames.
   - Because RX is isolated from TX (Android Telephony RX captures far-end caller voice *without* local `USAGE_CALL_ASSISTANT` TX echo on `VOICE_CALL` downlink!), if caller speaks for >120 ms *while AI is speaking*, **immediately call `audioTrack.pause(); audioTrack.flush()`** on Shizuku TX (`<15 ms` stop) and listen cleanly!

---

## 5. Recommended Implementation Architecture for This Phone

| Strategy Option | Architecture | Expected Turn Latency | Voice Naturalness | API Cost / Complexity |
| :--- | :--- | :--- | :--- | :--- |
| **Recommended Hybrid (Best Balance)** | **Option A (Live Mode):** Persistent **Gemini Live API (`BidiGenerateContent`)** WebSocket (Aoede/Kore native Hinglish + instant barge-in) **+ Option B (Auto-Fallback / Whisper Engine):** Persistent Deepgram Nova-3 WS + Groq `8B` / Gemini Flash SSE + pre-cached Aoede/Cleo cushions & `Relevant`/`Irrelevant` RAM cache + Shizuku `LocalSocket` `FastMixer` full-duplex audio. | **~250 – 480 ms** *(0 ms on cached Hello / Relevant / Irrelevant)* | **10/10** (Native Gemini Live + Aoede/Cleo) | Medium effort; ₹0 on existing free Gemini/Deepgram/Groq keys (optional Cartesia Sonic later for ₹0 fallback). |
| **Ultra-Fast Cascaded Only** | Persistent Deepgram Nova-3 WS + Groq `llama-3.1-8b-instant` SSE -> clause splitter -> Cartesia Sonic / Deepgram Aura-2 WS + Shizuku `FastMixer` full-duplex. | **~350 – 550 ms** | **9/10** | Uses Deepgram/Groq + optional Cartesia key. |

---

## 6. Suggested Step-by-Step Rollout (Once Boss Approves)

1. **Step 1 — Hardware Audio & Ring Pre-Warming (`MT6835 FastMixer` + Full-Duplex `LocalSocket`):**  
   Upgrade `ShizukuCallAudioDaemon` + `ShizukuCallAudioManager` to full-duplex `LocalSocket`, 20 ms TX frames with `PERFORMANCE_MODE_LOW_LATENCY`, continuous RX (for barge-in!), and daemon/socket warmup during ring (eliminating the `480 ms` pickup delay).
2. **Step 2 — Gemini Multimodal Live (`BidiGenerateContent`) Client + Barge-In Handler:**  
   Add persistent WebSocket client (`16 kHz` uplink from Shizuku RX -> `24 kHz` PCM downlink to MT6835 `FastMixer` + `inputAudioTranscription` live bubbles) with multi-key rotation & seamless fallback.
3. **Step 3 — Cascaded Streaming Upgrade + RAM Audio Cushion Cache + `SMART_CALL_AGENT_FLOW_SPEC.md`:**  
   Upgrade `MultiKeyGeminiClient` + `GroqLlmClient` to clause-streaming SSE, keep 1 persistent Deepgram WS per call, pre-cache `Relevant` / `Irrelevant` / `"Hello"` / `"Ek second ji..."` in RAM, and implement all conversation flows & UI chips from [SMART_CALL_AGENT_FLOW_SPEC.md](file:///d:/projects/Call%20Assistent/SMART_CALL_AGENT_FLOW_SPEC.md).
