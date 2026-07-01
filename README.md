# Call Recorder (Capacitor + React)

A basic mobile app built with **Capacitor + React (Vite)** that opens the phone
dialer with a typed number, records audio during the call, saves the recordings
locally, and plays them back — all through a **custom native Android plugin**.

> **TL;DR on call recording:** True two‑way call recording is **not possible for
> normal apps on Android 10+ using public APIs** (Google removed access to the
> call‑audio stream). This app implements the closest legal alternative —
> microphone recording kept alive by a foreground service — and documents the
> limitation. See [Android 10+ limitations](#android-10-call-recording-limitations).

---

## Features

- Enter a mobile number and open the system dialer (`ACTION_DIAL`).
- Android runtime permissions handled natively (`RECORD_AUDIO`, `CALL_PHONE`).
- Audio recording via a custom native plugin using `MediaRecorder`.
- Recording continues while the call is in the foreground via a
  **`microphone` foreground service** (required on Android 10+).
- Recordings saved to app‑private storage; the file path is returned to JS.
- List, **play**, and delete recordings (playback via native `MediaPlayer`).

---

## Project structure

```
Call Recorder/
├─ index.html                 # Vite entry
├─ vite.config.js
├─ capacitor.config.json      # appId, webDir = dist
├─ package.json
├─ src/                       # React web layer
│  ├─ main.jsx
│  ├─ App.jsx                 # UI + all plugin calls
│  ├─ styles.css
│  └─ plugins/
│     └─ callRecorder.js      # registerPlugin('CallRecorder') bridge
└─ android/
   └─ app/src/main/
      ├─ AndroidManifest.xml  # permissions + service registration
      └─ java/com/example/callrecorder/
         ├─ MainActivity.java             # registers the plugin
         ├─ CallRecorderPlugin.java       # @CapacitorPlugin — all JS methods
         └─ recorder/
            ├─ AudioRecorderManager.java  # MediaRecorder lifecycle + file I/O
            ├─ AudioPlayerManager.java    # MediaPlayer playback
            └─ RecordingService.java      # foreground service (type=microphone)
```

### Native plugin API (JS ⇄ Java)

| JS call (`CallRecorder.*`)       | Native behaviour                                             |
| -------------------------------- | ----------------------------------------------------------- |
| `dial({ number })`               | Opens the dialer with the number pre‑filled                 |
| `call({ number })`               | Places the call directly (needs `CALL_PHONE`)               |
| `checkPermissions()`             | `{ microphone, phone }` states (auto from Capacitor)        |
| `requestPermissions()`           | Prompts for `RECORD_AUDIO` + `CALL_PHONE`                   |
| `startRecording()`               | Starts FGS + `MediaRecorder`; returns `{ path, startedAt }` |
| `stopRecording()`                | Stops recorder; returns `{ path, name, duration, size, date }` |
| `listRecordings()`               | `{ recordings: [...] }`, newest first                       |
| `play({ path })` / `stopPlayback()` | Native `MediaPlayer` playback                            |
| `deleteRecording({ path })`      | Deletes the file                                            |

Playback completion is pushed back to JS via a `playbackComplete` event.

---

## Prerequisites

- **Node.js** 18+ and npm
- **JDK 17**
- **Android SDK** (Platform 34 + build‑tools). Set `ANDROID_HOME`, or create
  `android/local.properties` with `sdk.dir=<path-to-sdk>`.

---

## Setup & build

```bash
# 1. Install dependencies
npm install

# 2. Build the React web layer
npm run build

# 3. (first time only) add the Android platform — already committed here
npx cap add android

# 4. Copy web assets + plugins into the native project
npx cap sync android

# 5a. Build a debug APK from the CLI
cd android
./gradlew.bat assembleDebug        # Windows
# ./gradlew assembleDebug          # macOS / Linux
```

The APK is produced at:

```
android/app/build/outputs/apk/debug/app-debug.apk
```

A pre‑built copy is also included at the repo root: **`CallRecorder-debug.apk`**.

Handy shortcut (build web + sync + assemble):

```bash
npm run build:apk
```

Or open the project in Android Studio to run on a device:

```bash
npm run open:android
```

### Install on a device

```bash
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

---

## How to use

1. Launch the app and grant the microphone (and phone) permission when asked.
2. Type a mobile number and tap **Call & Record**. Recording starts and the
   system dialer opens with the number pre‑filled — tap the call button.
3. **Put the call on speakerphone** so the remote party is captured (see below).
4. Return to the app and tap **Stop**. The recording appears in the list.
5. Tap **▶** to play it back, **✕** to delete.

---

## Android 10+ call recording limitations

**This is the important part of the challenge.**

### Why real call recording no longer works

- On **Android ≤ 8 (and rooted/OEM builds)** apps could read the actual call
  audio via `MediaRecorder.AudioSource.VOICE_CALL` /
  `VOICE_DOWNLINK` / `VOICE_UPLINK`.
- Starting with **Android 9 (Pie)** Google began restricting these sources, and
  from **Android 10 (API 29)** they are **completely blocked for third‑party
  apps**. Using them requires the signature/privileged permission
  **`android.permission.CAPTURE_AUDIO_OUTPUT`**, which Google grants **only to
  system/pre‑installed apps** — a regular app installed from an APK/Play Store
  can never hold it.
- **Android 10** additionally silences the microphone for any app that is not in
  the foreground, and **Android 11+** hardened this further. The Play Store
  policy also bans use of the Accessibility API for call recording.

**Conclusion:** genuine two‑way, in‑line call recording is **impossible** for a
normal Capacitor/Cordova app on a modern, unrooted Android device using only
public APIs. The only apps that truly record both call legs are:

- system/OEM dialers (e.g. Google Phone “Call Recording”, where available), or
- apps on rooted devices / with special vendor privileges.

### The closest possible solution (what this app does)

- Records with **`MediaRecorder.AudioSource.MIC`** — the only audio source
  available to normal apps.
- Keeps the microphone grant alive after the app is backgrounded (which happens
  the instant the dialer opens) by running a **foreground service of type
  `microphone`** — this is mandatory on Android 10+ and is why
  `RecordingService.java` exists.

**Practical result / documented limitation:**

- Your own voice (the near end) is always captured clearly.
- The **remote party is only captured when the call is on speakerphone**, because
  their audio then plays through the loudspeaker and re‑enters the microphone.
  Without speakerphone, the far end will be faint or inaudible — this is an OS
  restriction, not a bug in the app.
- Audio quality/legibility of the far end depends on device speaker + mic.

This is the maximum achievable with public Android APIs, and it satisfies the
challenge’s requirement to *“implement the closest possible solution and document
the limitation.”*

### Legal note

Call recording is regulated differently across regions (one‑party vs two‑party
consent). Inform participants where required by law.

---

## Where recordings are stored

App‑private internal storage:

```
/data/data/com.example.callrecorder/files/recordings/CALL_<yyyyMMdd_HHmmss>.m4a
```

Format: **AAC in an MP4 (`.m4a`) container**, 44.1 kHz, 128 kbps. The native
plugin owns this folder and streams playback through `MediaPlayer`, so the files
stay sandboxed and don’t require external‑storage permissions.
```
