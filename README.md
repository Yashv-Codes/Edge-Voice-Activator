# Edge-Voice-Activator
> **"An offline-first voice assistant powered by custom edge wake-word detection and local speech recognition."**

---

### 🚀 About
A local, privacy-focused desktop assistant (**Friday**) built by bridging Python edge ML with a Java 25 control server and UI.

Instead of relying on cloud APIs, this project focuses on:
- **Custom wake-word detection** at the edge using a trained TFLite model (`custom_kws.tflite`)
- **Low-latency local transcription** via Faster-Whisper (INT8 / CTranslate2)
- **Clean Java–Python IPC** over localhost TCP loopback sockets (`5050` / `5051`)
- **Echo-safe state handling** using a lock-file mechanism (`/tmp/mac_speaking.lock`) so the mic pauses while responding

It combines machine learning, systems integration, and desktop UI into a single offline pipeline.

### 🎯 Purpose
- Run voice activation and speech processing completely offline
- Keep wake-word detection lightweight on edge hardware
- Coordinate Python ML workflows with a Maven-managed Java backend
- Maintain a clean, modular structure (`train_kws.py` for training, `edge_activator.py` & `JavaAsrServer.java` for runtime)

### 🛠️ Tech Stack
- **Languages:** Java (JDK 25) ☕ & Python 3 🐍
- **ML / Speech:** TensorFlow Lite (KWS), Faster-Whisper (INT8 / CTranslate2)
- **Build & IPC:** Maven, `org.json`, TCP Loopback Sockets
- **Platform:** macOS (native `say` TTS)
- **Editor & VCS:** VS Code, Git & GitHub

### ⚡ Run
`mvn exec:java` (Java server) + `python edge_activator.py` (Python wake-word listener, inside `venv`).

