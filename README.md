# 🤖 Generative Chat AI

**Generative Chat AI** is a modern, high-performance on-device AI chat application built with **Kotlin Multiplatform (KMP)** and **Compose Multiplatform**. It features an on-device local Large Language Model (**Llama 3.2 1B**) running natively via C++ (`llama.cpp`) alongside real-time **Web Search (RAG)** capabilities for up-to-date internet grounding.

---

## ✨ Features

- 🔒 **100% Private & Offline AI Inference**: Runs **Llama 3.2 1B Instruct (Q4_K_M GGUF)** locally on your smartphone CPU using native C++ without sending chat data to any external server.
- 🌐 **Live Web Search Grounding (On-Device RAG)**: Real-time search integration powered by **Tavily AI Search API**, injecting structured live web facts into the local model with interactive source citation cards.
- ⚡ **High-Performance Native C++ Engine**:
  - Direct JNI bindings with `llama.cpp` static CPU backend.
  - **Context Shifting (Infinite Context Window)**: Automatically rolls conversation context when exceeding 4096 tokens to prevent memory overflow and freezes.
  - **Batched Chunked Decoding**: Seamlessly ingests long web search contexts without buffer overflow.
- 🎨 **Modern & Responsive Jetpack Compose UI**:
  - **Buttery-Smooth Streaming**: Character-by-character fluid typing animation.
  - **Smart Chat Scrolling**: Reversed layout auto-scrolling with manual scroll retention while AI is generating.
  - **Adaptive Dark Mode & Material 3**: Sleek dark aesthetics, pulsating status orbs, and quick-prompt chips.
- 📥 **Automated On-Device Model Manager**: One-click in-app model downloader with automatic CDN redirect handling and file integrity verification.

---

## 🏗️ Architecture & Tech Stack

```
generative-chat-ai/
├── androidApp/               # Android Application Module
│   ├── src/main/cpp/         # Native C++ llama.cpp Inference Engine
│   │   ├── ai_chat.cpp       # JNI Bridge, Context Management & Sampler
│   │   ├── CMakeLists.txt    # NDK & static CPU backend build config
│   │   └── llama.cpp/        # Embedded high-performance llama.cpp core
│   └── src/main/kotlin/      # Android Platform Implementations & Providers
│       ├── MainActivity.kt
│       └── engine/           # AndroidInferenceProvider, TavilySearchProvider, ModelManager
└── shared/                   # Compose Multiplatform Shared Module
    └── src/commonMain/kotlin/
        ├── model/            # ChatMessage, WebSource, QuickPrompt
        ├── viewmodel/        # ChatViewModel & StateFlow UI state
        ├── ui/               # ChatScreen, ChatComponents, Material3 Theme
        └── engine/           # InferenceProvider & WebSearchProvider interfaces
```

- **Frontend / UI**: Kotlin Multiplatform, Compose Multiplatform, Material 3
- **Local AI Backend**: C++17, Android NDK (r25+), `llama.cpp`, GGUF Format
- **Web Grounding**: Tavily AI Search REST API (JSON)
- **Asynchronous / Concurrency**: Kotlin Coroutines & StateFlow

---

## 🚀 Getting Started

### Prerequisites
- **Android Studio** Ladybug (2024.2+) or newer
- **JDK 17** or **JDK 21**
- **Android SDK** API 34+
- **Android NDK** (version 25 or newer)
- **Physical Device / Emulator** with Android 8.0+ (ARM64-v8a recommended for best native CPU performance)

### 1. Clone the Repository
```bash
git clone https://github.com/liliktryawan/generative-chat-ai.git
cd generative-chat-ai
```

### 2. Configure Web Search API Key (Optional)
To enable the **🌐 Web Search** mode:
1. Get a free API Key from [Tavily AI](https://tavily.com).
2. Set your key in `androidApp/src/main/kotlin/com/my/aiassist/engine/TavilySearchProvider.kt`:
```kotlin
class TavilySearchProvider(
    private val apiKey: String = "YOUR_TAVILY_API_KEY"
) : WebSearchProvider
```

### 3. Build & Run
You can run the project directly through Android Studio or via CLI:
```bash
# Build and install on connected device
./gradlew :androidApp:installDebug

# Or using the included runner script:
./run
```

### 4. Download Model

You can obtain the **Llama 3.2 1B Instruct (GGUF)** model using either of these two methods:

#### Option A: In-App Download (Automatic)
1. Open the app on your device.
2. Tap the **"Download Model (~800 MB)"** banner at the top.
3. The app will fetch `Llama-3.2-1B-Instruct-Q4_K_M.gguf` from Hugging Face directly into app-private storage.

#### Option B: Manual Download via ADB (Fast Developer Setup)
Developers can download the model on their PC/Mac and push it directly to the connected device via ADB:
```bash
# 1. Download model file from Hugging Face
curl -L -o Llama-3.2-1B-Instruct-Q4_K_M.gguf "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf"

# 2. Push directly to the app's models directory on the Android device
adb shell "run-as com.my.aiassist mkdir -p files/models"
adb push Llama-3.2-1B-Instruct-Q4_K_M.gguf /data/local/tmp/
adb shell "run-as com.my.aiassist cp /data/local/tmp/Llama-3.2-1B-Instruct-Q4_K_M.gguf files/models/"
```

Once the model is loaded, the app status will display **"Llama 3.2 1B (Ready)"** and you are ready to chat!

---

## 📦 Building Distribution Packages (APK, AAB & IPA)

### 🤖 Android (APK & Google Play Bundle)

#### 1. Build Debug APK (For quick testing/sharing):
```bash
./gradlew :androidApp:assembleDebug
```
Output location:
`androidApp/build/outputs/apk/debug/androidApp-debug.apk`

#### 2. Build Release APK (Optimized production build):
```bash
./gradlew :androidApp:assembleRelease
```
Output location:
`androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk`

#### 3. Build Google Play App Bundle (AAB):
```bash
./gradlew :androidApp:bundleRelease
```
Output location:
`androidApp/build/outputs/bundle/release/androidApp-release.aab`

---

### 🍏 iOS (XCFramework & IPA)

#### 1. Generate Shared Kotlin XCFramework:
```bash
./gradlew :shared:assembleSharedReleaseXCFramework
```

#### 2. Build & Archive via Xcode:
1. Open the iOS project in Xcode:
   ```bash
   open iosApp/iosApp.xcodeproj
   ```
2. Select **Any iOS Device (arm64)** as the target.
3. In the top menu, click **Product > Archive**.
4. Once the Organizer window appears, select your build and click **Distribute App** to export the signed `.ipa` file or upload directly to **TestFlight / App Store**.

---

## 💡 Usage Modes

| Mode | Icon | Description |
| :--- | :---: | :--- |
| **Fast / Offline** | ⚡ | Ultra-fast on-device inference using the local Llama 3.2 1B model. Works 100% offline with zero internet needed. |
| **Web Search** | 🌐 | Real-time web retrieval via Tavily AI. The on-device model synthesizes the search findings into a coherent answer with source cards. |

---

## 🛡️ License

This project is licensed under the [MIT License](LICENSE).

---

## 🙏 Acknowledgements

- [llama.cpp](https://github.com/ggerganov/llama.cpp) by Georgi Gerganov for the exceptional C++ LLM engine.
- [Meta AI](https://ai.meta.com/llama/) for the Llama 3.2 1B Instruct model weights.
- [Tavily AI](https://tavily.com) for real-time AI search grounding.
- [JetBrains](https://www.jetbrains.com/lp/compose-multiplatform/) for Compose Multiplatform.