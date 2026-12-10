# MyShare — Cross-Platform LAN File Sharing

**MyShare** (`com.GonixStudio.MyShare`) shares photos, videos, APKs, folders, and documents at full LAN speed across **Android, iOS, Windows, and macOS** without cloud uploads or mobile data.

## Supported Platforms

| Platform | How It Connects | Install Required? |
|---|---|---|
| **Android** | Native app (`android-native/`) — Send, Receive, Nearby Discovery, QR Pairing, Play-clean manifest (`targetSdk 36`) | Android APK / AAB |
| **iOS (iPhone / iPad)** | Built-in Browser Portal (`http://<device-ip>:53317`) via QR scan or URL in Safari | Zero install |
| **Windows** | `desktop-companion/start-windows.bat` (auto-discovers on UDP `53318` + UI on `http://127.0.0.1:53319`) OR Browser Portal | Node.js 18+ (zero npm deps) or Browser |
| **macOS** | `desktop-companion/start-mac.sh` (auto-discovers on UDP `53318` + UI on `http://127.0.0.1:53319`) OR Safari Browser Portal | Node.js 18+ (zero npm deps) or Browser |

## Quick Start

### 1. Android App (`android-native/`)
```powershell
cd D:\android\MyShare\android-native
.\gradlew.bat :app:assembleDebug
```
- **Zero-install iOS / Windows / macOS sharing from Android**:
  - Open **Receive** to start the dual-protocol server and scan the QR code or open `http://<phone-ip>:53317` from iOS Safari, Windows Chrome/Edge, or macOS Safari.
  - Or select files on **Send** and tap **Share via Browser** so any computer or iPhone on the same Wi-Fi downloads them immediately.

### 2. Windows & macOS Desktop Companion (`desktop-companion/`)
Zero third-party dependencies — uses built-in Node.js modules only:
- **Windows**: Double-click `desktop-companion\start-windows.bat` (or run `node server.mjs`).
- **macOS**: Run `./desktop-companion/start-mac.sh` (or `node server.mjs`).
- Opens the desktop control panel at `http://127.0.0.1:53319` and broadcasts this PC/Mac as `WINDOWS` or `MACOS` on UDP `53318` while listening on dual-protocol TCP `53317`.
- Incoming files are SHA-256 verified and stored in `~/Downloads/MyShare`.

## Wire Protocol
- **Discovery**: UDP broadcast (`53318`) + mDNS (`_myshare._tcp.`)
- **Dual-Protocol Port (`53317`)**:
  - **Binary TCP**: `4-byte big-endian length + UTF-8 JSON` (`probe`, `offer`, `accepted`, raw byte stream, per-file SHA-256 ack).
  - **HTTP/1.1 Browser Portal**: Automatically routed on the same port when incoming bytes begin with HTTP verbs (`GET`, `POST`, `PUT`, `HEAD`, `OPTI`), powering Safari on iOS/macOS and Chrome/Edge on Windows.

