# AI Agent Android 🤖

An Android application that functions as an AI agent with an embedded Debian environment (via proot). Connect to any OpenAI-compatible LLM API, execute shell commands in a real Linux environment, and automate tasks — all from your phone.

## Features

- **AI Chat Interface** — Jetpack Compose UI with streaming responses
- **Embedded Debian** — Full Linux environment via proot (no root required)
- **Configurable LLM Backend** — Set any base URL + API key (OpenAI, Anthropic, Ollama, local LLMs)
- **Tool-Using Agent** — Automated LLM tool calling (shell, file read, web fetch)
- **Agent Pipeline** — Multi-turn conversation with automatic tool execution
- **Light/Dark Theme** — Follows system theme automatically

## Architecture

```
Android App (Kotlin/Jetpack Compose)
├── Chat UI              ← User messages + streaming responses
├── Agent Pipeline       ← Multi-turn LLM + tool call loop
├── LLM Client           ← OpenAI-compatible API client (SSE streaming)
├── Tool Registry        ← shell, file_read, web_fetch tools
├── Proot Bridge         ← JNI bridge to embedded Debian environment
└── Config Store         ← DataStore with encrypted API key
```

## Prerequisites

| Tool | Version |
|------|---------|
| Android Studio | Hedgehog (2023.1.1+) |
| JDK | 17+ |
| Android SDK | 34 |
| Gradle | 8.5 (wrapper included) |

Optional (for building rootfs + proot):
- `debootstrap` — to build the Debian rootfs
- musl cross-compiler — for proot (or build natively on aarch64)

## Quick Start

### 1. Clone and Build APK

```bash
git clone https://github.com/bankuz7/ai-agent-android.git
cd ai-agent-android

# Build the APK (see Build Steps below for full instructions)
./gradlew assembleDebug
```

> **Note:** The first build requires either (A) building the proot binary + rootfs locally, or (B) downloading them.

### 2. Install on Device

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

### 3. Configure

1. Open the app → tap **Settings** tab
2. Enter your **Base URL** (e.g., `https://api.openai.com`)
3. Enter your **API Key**
4. Enter your **Model name** (e.g., `gpt-4o`)
5. Tap **Save** → switch to **Chat** tab
6. Send a message and the agent will use the Debian environment.

## Full Build Steps

### Step A: Build the Debian Rootfs

Creates a minimal Debian rootfs (~80MB compressed) with bash, python, node, curl, git, etc.

```bash
# Requires root (for debootstrap)
sudo ./scripts/build-rootfs.sh

# Output: build/rootfs/debian_rootfs.tar.gz
# Copy to assets:
cp build/rootfs/debian_rootfs.tar.gz app/src/main/assets/
```

### Step B: Build proot Binary

```bash
# On aarch64 (native build):
sudo apt install build-essential git
git clone https://github.com/proot-me/proot.git
cd proot
make -C src
cp src/proot ../app/src/main/jniLibs/arm64-v8a/libproot.so

# Or use the cross-compilation script:
./scripts/build-proot.sh aarch64-linux-musl
cp build/proot-aarch64-linux-musl app/src/main/jniLibs/arm64-v8a/libproot.so
```

### Step C: Build APK

```bash
export ANDROID_HOME=~/Android/Sdk
./gradlew assembleDebug
```

## CI/CD Pipeline

The project includes a full GitHub Actions pipeline (`.github/workflows/build.yml`):

| Stage | Description |
|-------|-------------|
| `lint` | Kotlin lint + detekt |
| `unit-test` | JVM unit tests with MockK |
| `build-proot` | Cross-compiles proot for arm64 + x86_64 |
| `instrumentation-test` | Firebase Test Lab (3 devices) |
| `build-release` | Signed AAB + APK |
| `deploy` | Auto-publish to Play Store Internal Track |

Secrets required in GitHub:
- `FIREBASE_PROJECT_ID`
- `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`, `SIGNING_STORE_PASSWORD`
- `PLAY_SERVICE_ACCOUNT_JSON`

## Project Structure

```
app/src/main/java/com/youraiapp/
├── MainActivity.kt              # Navigation host
├── AgentApplication.kt          # Hilt app + WorkManager
├── agent/
│   ├── llm/                     # LLMClient, OpenAIClient, ConfigRepository
│   ├── models/                  # ChatMessage, ToolCall, AgentState
│   ├── pipeline/                # AgentPipeline, ToolRegistry, PromptBuilder
│   └── tools/                   # ShellTool, FileReadTool, WebFetchTool
├── bridge/                      # ProotManager, DebianSocket, ForegroundService
├── config/                      # SettingsScreen + ViewModel
├── di/                          # Hilt module
└── ui/                          # ChatScreen + ViewModel
```

## How the Agent Works

1. User sends a message → **AgentPipeline** starts
2. Pipeline sends message + tool definitions to the **LLM**
3. LLM responds with text or a **tool call** (e.g., `shell`)
4. Pipeline executes the tool via **ProotManager** in the Debian environment
5. Tool result is sent back to the LLM
6. LLM produces final response → streamed to the UI
7. Pipeline repeats up to `maxTurns` times for complex tasks

## Tech Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3
- **Architecture**: MVVM with Hilt DI
- **Networking**: OkHttp + SSE streaming
- **Serialization**: kotlinx.serialization
- **Storage**: DataStore Preferences
- **Background**: WorkManager + ForegroundService
- **Linux Env**: proot (ptrace-based chroot, no root)

## License

MIT
