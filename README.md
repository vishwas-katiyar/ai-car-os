# AI Car OS — Build Specification & README

An AI-first, voice-driven car dashboard Android app and lightweight backend designed to run smoothly on an older **Samsung Galaxy J2** (standalone demo) and project into real cars via **Android Auto** from an **Android 11+ phone (e.g., Samsung Galaxy S24 Ultra)** — or run directly on an **aftermarket Android head unit**.

> **Instructions for AI Coding Agents:** Follow the architecture, constraints, and hard platform boundaries in this document strictly. Do **not** substitute Jetpack Compose, do **not** invent custom Bluetooth video-streaming protocols, and do **not** attempt to replace Android Auto's system launcher on a stock factory car stereo. Build one phase at a time as listed in Section 10.

## 1. Project Scope & Platform Reality

| Target | How It Works | Supported? | 
| ----- | ----- | ----- | 
| **Galaxy J2 (Standalone Demo)** | Runs the custom dark-mode landscape dashboard UI natively; auto-launches on charger power or car Bluetooth connect; uses phone mic + car Bluetooth audio (A2DP) | Yes | 
| **S24 Ultra → Factory Car (Android Auto)** | Connects via USB cable or Wireless Android Auto (Bluetooth handshake + Wi-Fi); app icon appears automatically in the car launcher via `androidx.car.app.CarAppService` | Yes (uses Google-approved templates) | 
| **Aftermarket Android Head Unit** | Same APK installed directly on the stereo; optional `CATEGORY_HOME` launcher mode for full unrestricted custom UI | Yes | 
| **Galaxy J2 → Factory Android Auto** | Blocked — Android Auto requires **Android 11+** (late 2026 requirement) | **No** | 
| **Bluetooth-Only Screen Streaming** | Blocked — Bluetooth carries audio, mic, and basic metadata only, not video/UI | **No** | 
| **Replacing Stock Android Auto Home Screen** | Blocked — Google restricts third-party apps on stock cars to approved `androidx.car.app` templates | **No** | 

## 2. System Architecture

```
[Car Stereo / Head Unit]
   ├── Bluetooth A2DP (audio out) / Power (12V USB)
   └── Android Auto (via S24 Ultra USB or Wireless BT+Wi-Fi)
          │
          ▼
[android-app/ — Single Shared APK]
   ├── ui/CarDashboardActivity        (Landscape XML shell — J2, S24 Ultra, Android head unit)
   ├── car/MyCarAppService            (androidx.car.app projection — S24 Ultra -> Factory Car)
   ├── triggers/CarTriggerReceiver    (BT / Power auto-launch & disconnect sleep)
   ├── voice/VoiceManager             (Speech-to-text input + TextToSpeech output)
   ├── actions/ActionExecutor         (Executes Android Intents: Maps, Media, Dial, System)
   └── network/AiApiClient            (OkHttp POST /v1/command to backend)
          │
          ▼  (HTTP/HTTPS JSON over Hotspot / Local Wi-Fi)
[ai-backend/ — Python FastAPI]
   ├── POST /v1/command               (Text/voice command -> strict JSON intent)
   ├── GET  /health                   (Connectivity check for dashboard status indicator)
   └── LLM Adapter                    (Gemini Flash / Groq / swappable OpenAI-compatible API)

```

## 3. Repository Structure

```
ai-car-os/
├── README.md
├── ai-backend/
│   ├── main.py                  # FastAPI server with /v1/command and /health
│   ├── schemas.py               # Pydantic models for request/response validation
│   ├── llm_client.py            # Fast LLM wrapper returning strict JSON intents
│   ├── requirements.txt
│   └── .env.example             # LLM_API_KEY, LLM_MODEL, PORT
└── android-app/
    ├── build.gradle.kts
    ├── settings.gradle.kts
    └── app/
        ├── build.gradle.kts
        └── src/main/
            ├── AndroidManifest.xml
            ├── res/
            │   ├── layout/activity_car_dashboard.xml
            │   ├── layout/activity_settings.xml
            │   ├── xml/automotive_app_desc.xml
            │   └── values/colors.xml, strings.xml, themes.xml
            └── java/com/aicaros/app/
                ├── ui/CarDashboardActivity.kt
                ├── ui/SettingsActivity.kt
                ├── car/MyCarAppService.kt
                ├── car/CarSession.kt
                ├── car/CarMainScreen.kt
                ├── triggers/CarTriggerReceiver.kt
                ├── voice/VoiceManager.kt
                ├── actions/ActionExecutor.kt
                ├── network/AiApiClient.kt
                └── data/PreferencesManager.kt

```

## 4. Tech Stack & Strict Constraints

### Android App (`android-app/`)

* **Language:** Kotlin

* **UI Toolkit:** **Standard XML Views + ViewBinding** (NO Jetpack Compose — keeps RAM usage low and maintains compatibility with Galaxy J2)

* **SDK Levels:**

  * `minSdk`: `21` (Android 5.0) if targeting an older J2 on Android 5.1/6.0; bump to `23` or `24` if the J2 runs Android 6.0/7.1+. Verify with `Settings → About phone` before locking dependencies.

  * `compileSdk` / `targetSdk`: Latest stable Android SDK supported by Android Studio.

* **Networking:** `OkHttp` (plain JSON REST; support configurable `BASE_URL` so the J2 can hit a local HTTP proxy on a laptop/hotspot if older Android TLS certificates fail)

* **Car Projection:** `androidx.car.app:app` (`CarAppService` + `automotive_app_desc.xml`)

* **Voice:** Android `SpeechRecognizer` (fallback: manual text/demo preset buttons) + Android `TextToSpeech`

* **No Heavy SDKs:** Do not bundle on-device LLM weights, Firebase bloat, or image-loading libraries.

### AI Backend (`ai-backend/`)

* **Framework:** Python 3.11+ with **FastAPI** and **Uvicorn**

* **LLM Provider:** Fast, low-latency model (e.g., Gemini Flash or Groq) configured via environment variables (`.env`). **Never hardcode API keys in the Android APK or repo.**

* **Prompt Style:** System prompt must enforce strict JSON output matching Section 5, with spoken replies capped at **1 short sentence (max 20 words)** for driving safety.

## 5. Backend API Contract

### `GET /health`

Response (`200 OK`):

```
{ "status": "ok", "version": "0.1.0" }

```

### `POST /v1/command`

Request:

```
{
  "text": "Navigate to the nearest petrol pump",
  "context": {
    "device": "galaxy_j2",
    "lat": 22.7196,
    "lng": 75.8577,
    "current_speed_kmh": 0
  }
}

```

Response (`200 OK`) — **strict JSON schema, no markdown fences**:

```
{
  "action": "navigate",
  "target": "Nearest petrol pump",
  "value": null,
  "speech": "Navigating to the nearest petrol pump."
}

```

### Allowed `action` Values

| `action` | `target` | `value` | Android Execution (`ActionExecutor.kt`) | 
| ----- | ----- | ----- | ----- | 
| `navigate` | Place or address | `null` | `Intent(ACTION_VIEW, Uri.parse("google.navigation:q=<target>"))` with fallback to `geo:0,0?q=<target>` (works with Organic Maps / offline maps) | 
| `media` | `null` | `"play" | "pause" | "next" | "previous"` | `AudioManager.dispatchMediaKeyEvent(...)` | 
| `call` | Phone number or contact query | `null` | `Intent(Intent.ACTION_DIAL, Uri.parse("tel:<target>"))` (safe; does not auto-dial) | 
| `system` | `"volume" | "brightness"` | `"up" | "down" | "mute"` | Adjust stream music volume or window screen brightness | 
| `answer` | `null` | `null` | Speak `speech` only via `TextToSpeech` (no intent launched) | 

If an unrecognized or unsafe command is received, return `action: "answer"` with a polite short fallback message.

## 6. Android Dashboard UI Spec (`activity_car_dashboard.xml`)

Optimized for **4.7"–5.0" landscape screens** (Galaxy J2) and glanceability while driving:

* **Orientation:** Locked to `sensorLandscape`, fullscreen dark theme (`#0A0D12` background, high-contrast `#FFFFFF` text, `#00D4FF` accent).

* **Screen Awake:** `FLAG_KEEP_SCREEN_ON` enabled only while connected to power/Car Mode.

* **No multi-line chat walls.** Display only a single short status/reply line at the bottom.

* **5 Core Touch Targets:**

  1. **Top Bar:** Live Clock, GPS Speed (`km/h`), and tiny status dots (`BT`, `NET`, `API`).

  2. **Center Hero (35–40% of screen):** Giant **Tap-to-Talk AI Voice** button with pulsing listening state.

  3. **Media Cluster:** Previous, Play/Pause, Next buttons.

  4. **Quick Tile — Maps:** Opens configured navigation app.

  5. **Quick Tile — Settings / Presets:** Opens `SettingsActivity` (backend URL, target car Bluetooth device MAC/name, demo preset commands toggle).

* **Optional OS Mode:** Include a commented/toggleable `android.intent.category.HOME` intent filter so the APK can serve as the default launcher on the J2 or an aftermarket Android head unit.

## 7. Auto-Detection & Car Mode Components

### `CarTriggerReceiver.kt`

* Listens for:

  * `BluetoothDevice.ACTION_ACL_CONNECTED` (filters by user-selected car stereo MAC/name saved in `PreferencesManager`)

  * `Intent.ACTION_POWER_CONNECTED` (optional setting for 12V ignition auto-start)

  * `Intent.ACTION_POWER_DISCONNECTED` / `ACTION_ACL_DISCONNECTED` (pauses media, dims screen)

* **Android 10+ Caveat (S24 Ultra & modern head units):** Background Activity launches require the user to grant **"Display over other apps"** (`SYSTEM_ALERT_WINDOW`) once in `SettingsActivity`. On Android 5.1–7.1 (older J2), direct launch works out of the box.

### `MyCarAppService.kt` (Android Auto Projection)

* Uses `androidx.car.app.CarAppService` + `CarMainScreen` extending `Screen`.

* Declared in `AndroidManifest.xml` with:

  * `<intent-filter>` action `androidx.car.app.CarAppService`

  * `<meta-data android:name="com.google.android.gms.car.application" android:resource="@xml/automotive_app_desc" />`

* Reuses the **exact same `AiApiClient` and `ActionExecutor`**, displaying approved templates (e.g., `PaneTemplate` / `GridTemplate` with Voice Command, Quick Navigate, Media Controls, and last short AI response).

## 8. Setup, Testing & Showcase Workflow

### Run the Backend Locally

```
cd ai-backend
python -m venv .venv && source .venv/bin/activate  # On Windows: .venv\Scripts\activate
pip install -r requirements.txt
cp .env.example .env   # Add your LLM_API_KEY
uvicorn main:app --host 0.0.0.0 --port 8000

```

Verify: `http://<your-laptop-ip>:8000/health` returns `{"status":"ok"}`.

### Device Setup

1. **Galaxy J2 (Standalone Demo):**

   * Enable Developer Options & USB Debugging.

   * Optionally debloat unused background apps via ADB to protect 1 GB RAM.

   * Install APK, open `SettingsActivity`, set `BASE_URL` to `http://<laptop-ip>:8000` (on same Wi-Fi/hotspot), and select the car Bluetooth device.

   * Keep **offline maps** (e.g., Organic Maps) and a few local MP3s available for weak-signal demos.

2. **S24 Ultra (Factory Android Auto Demo):**

   * Install the **same APK**.

   * On the phone: *Settings → Android Auto → tap Version 10 times → ⋮ menu → Developer settings → enable **Unknown sources***.

   * Test first on a laptop with Google's **Desktop Head Unit (DHU)** simulator, then plug into a factory Android Auto car via USB (or Wireless AA).

   * Your app icon appears automatically in the car's Android Auto launcher.

## 9. Known Gotchas & Safety Guardrails

* **Expired SSL/TLS on Android 5.1/6.0:** Older J2 ROMs often fail modern HTTPS calls. Use local HTTP to the FastAPI proxy on your laptop/hotspot for demos (`android:usesCleartextTraffic="true"` scoped to debug/local dev or network security config).

* **Bluetooth Mic (HFP/SCO) Reliability:** Car Bluetooth audio output (A2DP) is reliable, but capturing voice from a car's built-in mic on old Samsung ROMs can lag or fail. Default to the **phone's own mic** for input and **car Bluetooth** for audio output.

* **1 GB RAM Low-Memory Killer:** Keep the APK lean and close unused apps before running navigation alongside the dashboard on the J2.

* **Heat & Battery Safety:** Never leave an older J2 charging in direct windshield sunlight. Use an AC vent mount during demos and unplug when parked.

* **Demo Presets:** Include 3–4 optional one-tap preset buttons (hidden behind a Settings toggle) so live presentations still work if room Wi-Fi/mobile data drops.

## 10. Phased Implementation Plan (Feed One Phase at a Time to AI)

* **Phase 1 — Backend (`ai-backend/`):** Create `main.py`, `schemas.py`, `llm_client.py`, `requirements.txt`, `.env.example`. Verify `GET /health` and `POST /v1/command` with `curl`.

* **Phase 2 — Android Skeleton & Dashboard UI:** Create Kotlin + XML project (`minSdk` matched to target J2), `CarDashboardActivity`, `SettingsActivity`, `PreferencesManager`, GPS speed + clock, and giant Voice button. Verify APK builds and runs smoothly in landscape on the J2.

* **Phase 3 — Voice, API & Action Execution:** Add `AiApiClient`, `VoiceManager` (STT + TTS), and `ActionExecutor` supporting all 5 JSON actions (`navigate`, `media`, `call`, `system`, `answer`). Verify end-to-end command execution over Wi-Fi.

* **Phase 4 — Auto-Detection & Lifecycle:** Add `CarTriggerReceiver` (BT/power connect + disconnect), car Bluetooth picker in Settings, and optional `CATEGORY_HOME` launcher filter.

* **Phase 5 — Android Auto Projection (`S24 Ultra`):** Add `androidx.car.app` dependency, `automotive_app_desc.xml`, `MyCarAppService`, `CarSession`, and `CarMainScreen`. Test via Desktop Head Unit (DHU) and then on a real car.

* **Phase 6 — Demo Polish:** Add offline demo preset toggle, clean connection status indicators, error handling for unreachable backend, and release APK signing.