# JARVIS AI — Android starter project

A beginner-friendly Kotlin/Jetpack Compose Android assistant starter for a Vivo Y22 and other Android phones.

## Included in this first build
- Futuristic dark JARVIS-style interface
- Speech-to-text input using Android's speech recognizer (internet/service availability depends on device)
- Text-to-speech replies
- Offline command handling: time, date, open YouTube, WhatsApp, Chrome, Settings, open dialer, web search
- Optional online AI mode using the OpenAI Responses API
- API key stored using AndroidX EncryptedSharedPreferences
- GitHub Actions workflow to build a debug APK automatically

## Important limitations
This is a **starter MVP**, not a movie-level always-listening assistant. Android restricts background microphone access; wake-word detection, reliable background service, advanced device controls, WhatsApp message sending, alarms, and smart-home integrations need additional implementation and permissions.

Online AI requires an OpenAI API key and API billing. A ChatGPT subscription does not include API credits. The key is stored encrypted on this device, but embedding a personal API key in a distributed consumer app is not a secure production architecture. For a public release, use a private backend that holds the key.

## Build the APK with GitHub Actions (no Android Studio needed)
1. Create a new GitHub repository named `JARVIS-AI-Android`.
2. Upload all files and folders from this project.
3. Open the repository's **Actions** tab.
4. Run the workflow named **Build Android APK** (or push a commit to `main`).
5. Open the completed workflow run and download the `JARVIS-debug-apk` artifact.
6. Transfer the APK to your Vivo Y22, open it, and allow installation from that source when Android asks.

## Build locally
Install Android Studio with JDK 17 and Android SDK Platform 35, then open this folder and build the `app` debug variant.

## API key setup
In the app, choose **ONLINE AI** and enter your OpenAI API key. Keep it private. API requests go to `https://api.openai.com/v1/responses` using model `gpt-4.1-mini`.

## Package
- Application ID: `com.dhanush.jarvis`
- Minimum Android: 8.0 (API 26)
- Target SDK: 35
