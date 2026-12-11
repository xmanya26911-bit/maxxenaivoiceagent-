# MAXXENVOICE

**Your phone, controlled by intelligence.**

MAXXENVOICE is a native Kotlin and Jetpack Compose Android AI voice-control assistant powered by **NVIDIA Nemotron 3 Nano Omni** (`nvidia/nemotron-3-nano-omni-30b-a3b-reasoning`) through the **BluesMinds** OpenAI-compatible API.

---

## Core Capabilities

- **BluesMinds AI Integration (User-Supplied Key)**
  - Default Base URL: `https://api.bluesminds.com/v1`
  - Default Model: `nvidia/nemotron-3-nano-omni-30b-a3b-reasoning`
  - Endpoint: `POST /chat/completions`
  - Streaming SSE responses, OpenAI-format tool/function calling, independent capability probing (`Test Connection`), and configurable Base URL / Model ID in **AI Configuration**.
  - Zero hardcoded API keys: user-supplied keys are encrypted via **Android Keystore (`AES-256-GCM`)** and never written to source files or logs.
- **Local Wake-Word Engine (`MAXXEN` & `HELLO AI`)**
  - On-device `AudioRecord` 16kHz Voice Activity Detection (VAD), phonetic matching, per-phrase voice calibration, and TTS echo suppression inside a visible **Foreground Microphone Service** (`foregroundServiceType="microphone"`).
  - Never uploads continuous background audio.
- **Multilingual Voice Pipeline (English, Hindi & Hinglish)**
  - Android `SpeechRecognizer` + `TextToSpeech` with barge-in speech interruption, adjustable speed/pitch/voice, and a dedicated **Hindi / Hinglish Normalization Layer** that translates Devanagari and Romanized Hinglish commands before reasoning.
- **Three-Tier Android Phone Control Engine**
  - **Level 1 (Safe Auto-Execute):** Launch/search apps, return home, open Settings sections, battery & connectivity telemetry, current time, camera flashlight, media volume, media playback controls.
  - **Level 2 (Confirmation Required):** Contacts search, SMS/WhatsApp composer intents, phone calls, notification reader (`NotificationListenerService`), single-frame screen understanding (`MediaProjection`), and optional UI automation (`AccessibilityService`).
  - **Level 3 (Restricted / Blocked):** Financial transfers, data deletion, password/security changes, OTP/credential extraction, and permission-grant bypasses are strictly blocked.
- **Strictly Device-Local Memory & Audit Logs**
  - Conversations, user-approved preferences, frequent apps, and automation audit logs are stored locally in **Room** and **DataStore**, with full user deletion controls in **Privacy & Memory**.

---

## API Configuration Instructions

1. Launch **MAXXENVOICE**. On first launch, the **AI Provider Setup** screen appears.
2. Paste your personal **BluesMinds Bearer API key**.
3. Tap **Test Connection** to verify authentication, model availability, SSE streaming, and tool-calling support.
4. Tap **Save Securely & Launch MAXXENVOICE**.
5. To replace, rotate, or delete your key—or point to a personal backend proxy URL—open **Dashboard -> AI Configuration**.

> **Security Note:** Direct personal mode sends requests from the device to the configured endpoint using your Keystore-encrypted key. For multi-user or enterprise deployments, route requests through a server-side proxy URL configured in **Advanced Settings**.

---

## Android Permissions & Background Limitations

- **Opt-In Permissions:** Runtime permissions (`RECORD_AUDIO`, `POST_NOTIFICATIONS`, `READ_CONTACTS`, `CALL_PHONE`) and system services (`AccessibilityService`, `NotificationListenerService`, `WRITE_SETTINGS`, `MediaProjection`) are disabled by default and managed transparently inside **Permissions Manager**.
- **Android Background Restrictions:** On Android 14+, microphone foreground services require an active foreground launch and persistent notification. Wake-word detection may pause after a user force-stop, device reboot, or aggressive OEM battery optimization unless exempted in Android Battery settings.

---

## Build & Testing Instructions

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```
The generated APK is output to:
`app/build/outputs/apk/debug/app-debug.apk`

### Run Unit & Robolectric Tests
```bash
./gradlew :app:testDebugUnitTest
```
