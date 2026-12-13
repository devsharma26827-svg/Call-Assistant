# Contributing to AI Call Assistant

This repository is licensed under a **Proprietary Source-Available & Non-Modification License** (`Copyright (c) 2026 Dev Sharma`). Pull requests or external distributions require prior written permission from the author (**Dev Sharma**). Follow these rules for authorized maintenance:

## Ground Rules

1. **Never commit secrets:** Keep `.env`, API keys, keystores, and personal test logs out of git. Always verify with `git status` before committing.
2. **Keep `.env.example` synchronized:** If you add a new environment variable in `voice-agent/` or `app/`, document it with an empty/placeholder value in `voice-agent/.env.example` and `docs/REQUIREMENTS.md`.
3. **Preserve hardware compatibility:** Avoid breaking unrooted Android 10–15 (`minSdk = 29`, `targetSdk = 35`) behavior. Keep `InCallService.onBind()` non-null (`ROLE_DIALER` requirement) and keep explicit `AttributionSource` handling in `ShizukuCallAudioDaemon`.

## Local Development & Verification

Run unit tests and assemble the Android debug build before opening a pull request:

```bash
./gradlew :voice-ai-core:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

On Windows PowerShell:

```powershell
.\gradlew.bat :voice-ai-core:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

## Module Boundaries

- **`voice-ai-core/`**: Pure Kotlin networking, audio conversion (`TelephonyPcmConverter`, `Pcm48kResampler`), STT (`DeepgramSttClient`), TTS (`EdgeNeuralTtsClient`, `DeepgramTtsClient`, `KokoroTtsClient`), and multi-key LLM rotation (`GeminiKeyRotator`, `MultiKeyGeminiClient`) with JVM unit tests.
- **`app/`**: Android Jetpack Compose Liquid Glass UI, Telecom services (`AssistantCallScreeningService`, `AssistantInCallService`), Floating Overlay, `ShizukuCallAudioDaemon`, `ShizukuCallAudioManager`, `CallAudioRecorder`, and `VoiceAssistantEngine`.
- **`voice-agent/` & `voip-bridge/`**: Optional Python LiveKit Cloud SIP worker and Node.js WebSocket relay for Carrier Conditional Call Forwarding (`SILENT_VOIP_BRIDGE` mode).

## Pull Request Checklist

- All `:voice-ai-core:testDebugUnitTest` and `:app:testDebugUnitTest` tests pass without skipped or weakened assertions.
- New behavior is covered by unit tests where pure Kotlin logic applies.
- Documentation (`README.md`, `docs/REQUIREMENTS.md`, `CHANGELOG.md`) is updated for user-facing changes.
