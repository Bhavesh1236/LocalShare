# MyShare Architecture

## 1. System Topology

```text
D:\android\MyShare\
├── android-native\          # Kotlin + Jetpack Compose Android app (targetSdk 36, minSdk 26)
│   └── app\src\main\java\com\myshare\app\
│       ├── network\
│       │   ├── DiscoveryAndTransferEngine.kt  # Dual-protocol TCP/HTTP + UDP 53318 + NSD
│       │   ├── BrowserWebUi.kt                # Embedded Safari/Chrome portal HTML/JS
│       │   └── NetworkAndQr.kt                # Wi-Fi IP discovery + QR parsing/generation
│       ├── service\MyShareTransferService.kt  # Foreground dataSync notification & WakeLock
│       ├── security\SecurityCore.kt           # SHA-256 integrity, filename/URI validation
│       ├── viewmodel\MyShareViewModel.kt      # Transfer orchestration & persistent state
│       └── ui\                                # Portrait-locked M3 dark & emerald UI
├── desktop-companion\       # Zero-dependency Node.js companion for Windows & macOS
│   ├── server.mjs           # Dual-protocol TCP/HTTP (53317) + UDP (53318) + UI (53319)
│   ├── start-windows.bat
│   ├── start-mac.sh
│   └── test\protocol.test.mjs
└── docs\
    ├── ARCHITECTURE.md
    └── EXECUTION_FLOW.md
```

## 2. Dual-Protocol Transport Design

Both the Android app (`DualProtocolTransferEngine`) and the Windows/macOS Desktop Companion (`desktop-companion/server.mjs`) listen on TCP port `53317` and distinguish peer types from the first 4 bytes of each socket:

1. **HTTP/1.1 Peer (iOS Safari, macOS Safari, Windows Browser)**
   - Triggered when the connection starts with `GET `, `POST`, `PUT `, `HEAD`, or `OPTI`.
   - Exposes `GET /`, `GET /api/info`, `GET /api/shared`, `GET /api/download`, `POST /api/offer`, and `POST /api/upload`.
   - Requires no client-side installation on iOS, Windows, or macOS.
2. **Native Binary Peer (Android ↔ Android ↔ Windows ↔ macOS)**
   - Framed JSON control messages (`4-byte big-endian int32` length prefix + UTF-8 JSON) paired with raw streaming file bytes and per-file SHA-256 verification.

## 3. Android Store Compliance (Play Console Safe)
- Compiles and targets API 36 (`compileSdk = 36`, `targetSdk = 36`).
- Uses `NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE` for immediate foreground feedback during `dataSync` transfers.
- Relies exclusively on Android's system Photo Picker / SAF (`ACTION_OPEN_DOCUMENT` / `GetMultipleContents`) with zero broad `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / storage manifest permissions.

