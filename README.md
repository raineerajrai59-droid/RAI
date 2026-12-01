# RAI — Recognizing Artificial Influence

> **"Your Mind. Your Decisions. Your Control."**
>
> **RAI: A Privacy-Preserving AI-Based Digital Influence Detection and Decision Protection System.**

---

## 1. Project Overview

**RAI (Recognizing Artificial Influence)** is a native Android application built with Kotlin, Jetpack Compose, and Material 3. It helps users recognize potential psychological influence techniques, deceptive communication cues, suspicious link structures, emotional pressure, and financial manipulation signals in digital content.

Instead of acting as a definitive psychological evaluator or simply labeling content "safe" or "unsafe", RAI surfaces:
- **Identifiable linguistic signals** across 10 transparent categories
- **Exact highlighted evidence** inside the original message
- **Why each technique can influence decisions**
- **Uncertainty notes and confidence limitations**
- **Actionable decision-protection suggestions and calm reflection questions**

---

## 2. Features Implemented

- **Branded Splash & 3-Step Onboarding**: Explains digital influence, evidence-based signals, and privacy-first controls without requesting sensitive permissions.
- **Home Dashboard**: Quick analysis input card, live Room-backed recent activity, share workflow guide, and real workspace overview cards (never fabricated statistics).
- **Content Analysis Engine**:
  - **On-Device Heuristic Engine (Default)**: Transparent, rule-based analyzer covering 19+ influence signal categories (fear, urgency, FOMO, scarcity, social pressure, authority, emotional appeals, guilt/shame, financial persuasion, ideological framing, selective presentation, unsupported claims, false certainty, repeated narratives, call-to-action pressure, persuasive storytelling, us-versus-them, deceptive marketing, and synthetic style cues).
  - **Direction of Influence**: Explains the primary and secondary apparent persuasive directions (e.g., encouraging a purchase, investment, fear/caution, trust/distrust, ideological viewpoint, engagement, or neutral/unclear) alongside supporting evidence and alternative interpretations.
  - **Optional External AI Integration**: Modular `AiAnalysisProvider` supporting OpenAI-compatible and Google Gemini HTTPS endpoints with strict JSON schema validation (`LlmSchemaValidator`) and automatic fallback to local heuristics on failure/offline.
- **10-Section Influence Analysis Report**: Content Overview, What the Content Is Saying, Direction of Influence, Influence Techniques & Evidence Highlighting, Emotional Signals, Claims & Evidence, Persuasive Structure, Reflection, Decision Protection, and Limitations.
- **Offline Safe Link & Social Media URL Inspection**: Parses URL structure locally without fetching or resolving URLs; detects social media links (Instagram, YouTube, X, Facebook, TikTok, Telegram) and explicitly notifies users when actual media is inaccessible rather than scraping.
- **Multimedia Video & Audio Pipeline**:
  - **Video**: `MediaMetadataRetriever` metadata & thumbnail preview, `VideoFrameSampler` keyframe sampling + on-device ML Kit OCR for captions/overlays, and `MediaExtractor` + `MediaMuxer` AAC audio extraction.
  - **Audio**: Supports MP3, WAV, M4A, AAC, OGG, and Opus inspection with inline playback preview, manual transcript/caption input, and optional user-consented external AI transcription (OpenAI Whisper / Google Gemini)—never inventing transcripts offline.
- **Android System Share Receiver & Review Screen**: Accepts `ACTION_SEND` and `ACTION_SEND_MULTIPLE` (`text/plain`, `text/html`, `image/*`, `video/*`, `audio/*`), safely caches `content://` streams into app-private cache, shows visible stage-by-stage processing with cancellation support, and opens the **Content received** review screen before any analysis runs.
- **Room-Backed Analysis History**: Searchable and filterable by signal level and analysis type, with single-record and bulk deletion.
- **Pattern Insights**: Longitudinal charts (technique frequency bar chart & signal trend chart) computed strictly from saved local records without psychological profiling.
- **Privacy Dashboard & Settings**: Toggle history auto-saving, export saved analyses as JSON (`ACTION_CREATE_DOCUMENT`), clear history, delete all local data and keys, configure encrypted optional API keys, and switch light-theme presets.
- **Optional User-Controlled Notification Awareness**: `NotificationListenerService` disabled by default; requires explicit Android OS permission + in-app toggle, skips OTP/verification-code patterns, excludes user-chosen packages, and never stores raw notification bodies or transmits them to the cloud.

---

## 3. Architecture & Technologies

- **UI**: Jetpack Compose + Material 3 + Navigation Compose + Coil
- **Architecture**: MVVM + Domain Engines + Repository + Constructor DI (`RaiAppContainer`)
- **Concurrency**: Kotlin Coroutines & StateFlow
- **Persistence**: Room (`2.6.1`, KSP) + Jetpack DataStore Preferences (`1.1.1`)
- **Security**: `AndroidKeyStore` AES-256-GCM encryption for optional user-entered API keys (`KeystoreApiKeyStore`), HTTPS-only `network_security_config.xml` (`cleartextTrafficPermitted="false"`), zero raw content or API key logging
- **Networking**: OkHttp (`4.12.0`) + `kotlinx.serialization` (`1.7.3`)
- **On-Device OCR**: Google ML Kit Text Recognition (`16.0.1`)
- **Testing**: JUnit 4, Kotlinx Coroutines Test, Robolectric (`4.14.1`), Room In-Memory Testing

---

## 4. Folder Structure

```text
RAI/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── res/                         # Adaptive launcher icons, strings, light theme, network security config
│       │   └── java/com/rai/app/
│       │       ├── RaiApplication.kt
│       │       ├── MainActivity.kt          # Entry point + ACTION_SEND Share intent handler
│       │       ├── di/RaiAppContainer.kt    # Dependency container & ephemeral session state
│       │       ├── domain/
│       │       │   ├── model/AnalysisModels.kt
│       │       │   └── engine/
│       │       │       ├── InfluenceRuleCatalog.kt
│       │       │       ├── HeuristicContentAnalyzer.kt
│       │       │       ├── UrlAnalyzer.kt
│       │       │       ├── PatternInsightsEngine.kt
│       │       │       └── DemoSamples.kt
│       │       ├── data/
│       │       │   ├── ai/                  # AiAnalysisProvider, LlmResponseSchema, ExternalLlmProvider, AnalysisCoordinator
│       │       │   ├── local/               # Room Entity, DAO, Database, Repository
│       │       │   ├── ocr/                 # OcrTextExtractor (ML Kit)
│       │       │   ├── preferences/         # UserPreferencesRepository (DataStore)
│       │       │   └── security/            # ApiKeyStore (AndroidKeyStore AES-GCM)
│       │       ├── service/                 # RaiNotificationListenerService
│       │       └── ui/
│       │           ├── theme/               # Light palette, typography, Material 3 theme
│       │           ├── components/          # Branded RaiLogo, signal badges, charts, cards
│       │           ├── viewmodel/           # Screen ViewModels
│       │           ├── screens/             # All 12+ Compose screens
│       │           └── navigation/          # RaiNavGraph & bottom navigation
│       └── test/java/com/rai/app/           # Unit & Robolectric Room/DataStore tests
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── README.md
```

---

## 5. Setup, Build & Installation Instructions

### Prerequisites
- **Android Studio** (Ladybug or newer recommended) or **Android SDK Platform 35** + **Build Tools 35.0.1**
- **JDK 17 or JDK 21** (configured via `org.gradle.java.home` in `gradle.properties` for Android Studio JBR; adjust if building on another machine)

### Build Debug APK (Windows PowerShell)
```powershell
.\gradlew.bat assembleDebug
```
The generated APK will be located at:
`app\build\outputs\apk\debug\app-debug.apk`

### Install onto a Connected Android Device / Emulator
```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
*(Or open the `RAI` folder in Android Studio and click **Run ▶**.)*

---

## 6. Optional External AI API Key Setup

RAI works **100% offline** out of the box using its local heuristic engine. No API key is hardcoded or required.

If you want to test optional LLM-assisted analysis:
1. Open **Settings → Optional External AI Provider**.
2. Choose **OpenAI-Compatible** or **Google Gemini**.
3. Verify the HTTPS endpoint and model name (e.g., `gpt-4o-mini` or `gemini-2.0-flash`).
4. Paste your own API key (encrypted locally with AndroidKeyStore AES-256-GCM).
5. Enable **Enable External AI Analysis** and check the explicit **consent confirmation**.
6. Tap **Save Configuration**.

If the network is offline, rate-limited, or returns malformed JSON, RAI automatically falls back to its local heuristic engine and notifies you clearly.

---

## 7. Running Tests

```powershell
.\gradlew.bat testDebugUnitTest
```

Tests cover:
- Heuristic detection across all 10 influence categories (`URGENCY`, `FEAR`, `FOMO`, `SCARCITY`, `SOCIAL_PRESSURE`, `AUTHORITY`, `EMOTIONAL_PRESSURE`, `FINANCIAL_MANIPULATION`, `DECEPTIVE_FRAMING`, `SYNTHETIC_STYLE_INDICATORS`)
- Labeled benign, marketing, and high-pressure dataset evaluation (false positives & false negatives)
- URL structural parsing, HTTPS non-safety caveat, Punycode, IP hosts, `@` tricks, and shorteners
- Room database CRUD, JSON export, `PatternInsightsEngine`, and DataStore privacy settings via Robolectric
- External LLM strict JSON schema validation, fabricated-quote filtering, and coordinator fallback

---

## 8. Permissions & Privacy Architecture

- **`INTERNET`**: Used *only* when you explicitly configure an API key, enable External AI, and give consent.
- **Photo Picker (`PickVisualMedia`)**: Uses Android's system picker so no broad storage permissions are requested.
- **`BIND_NOTIFICATION_LISTENER_SERVICE`**: Optional; Android requires the user to manually enable it in System Settings. Disabled by default.

---

## 9. Known Limitations & Future Improvements

### Known Limitations
- **Local heuristics** rely on English phrase and pattern rules; subtle sarcasm, non-English text, or implicit manipulation may not be caught.
- **Synthetic/AI-style indicators** cannot reliably verify whether text was AI-generated.
- **URL inspection** checks structural indicators offline only and does not query live threat-intelligence feeds.
- **ML Kit OCR** accuracy depends on screenshot clarity and Latin script support.

### Future Improvements
- Multi-language heuristic rule packs and localized UI strings.
- Optional user-consented safe-browsing API adapter behind a privacy-preserving proxy.
- On-device lightweight TFLite / MediaPipe text classifier pluggable via `AiAnalysisProvider`.
