# MyShare Execution Flow

## Cross-Platform Transfer Flows

```mermaid
sequenceDiagram
    participant Phone as Android MyShare App
    participant Companion as Windows / macOS Companion
    participant iOS as iPhone / Browser (Safari / Chrome)

    Note over Phone,Companion: Automatic Discovery (UDP 53318 + mDNS _myshare._tcp.)
    Companion-->>Phone: UDP Beacon {app:"MyShare", deviceType:"WINDOWS|MACOS", port:53317}
    Phone-->>Companion: UDP Beacon {app:"MyShare", deviceType:"PHONE", port:53317}

    Note over Phone,Companion: Native Binary TCP Transfer (Port 53317)
    Phone->>Companion: 4B Len + {"type":"offer", files:[{sha256, sizeBytes}]}
    Companion-->>Phone: 4B Len + {"accepted":true}
    Phone->>Companion: Raw Binary Stream (exact sizeBytes)
    Companion->>Companion: Compute SHA-256 & write to Downloads/MyShare
    Companion-->>Phone: 4B Len + {"ok":true}

    Note over iOS,Phone: Zero-Install iOS / Browser Portal (Port 53317 HTTP)
    iOS->>Phone: GET http://<phone-ip>:53317/
    Phone-->>iOS: Embedded Browser Web UI
    iOS->>Phone: POST /api/offer + POST /api/upload (or GET /api/download)
    Phone-->>iOS: {"ok":true, "sha256": "..."}
```

