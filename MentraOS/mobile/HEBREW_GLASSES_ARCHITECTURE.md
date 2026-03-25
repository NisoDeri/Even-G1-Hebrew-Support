# Hebrew on Glasses — Architecture & Build Guide

## Overview

This feature adds Hebrew text display support to Even Realities G1 glasses
via the MentraOS mobile app. Since the G1 firmware has no Hebrew font, we
render Hebrew text into a **576×136 1-bit bitmap** on the Android phone and
send it over BLE using the G1 BMP protocol.

## Notification Flow

```
Android OS                       MentraOS Mobile App                     G1 Glasses
──────────                       ───────────────────                     ──────────
Notification posted   →   NotificationListenerServiceImpl
                                      │
                          NotificationListener.onNotificationPosted()
                                      │
                          HebrewNotificationManager.onNotificationReceived()
                                      │
                          ┌──── containsHebrew(text)? ────┐
                          │ YES                            │ NO (& imageForLatin off)
                          ▼                                ▼
                  HebrewTextRenderer              (skip, or use text pipeline)
                  .renderNotification()
                          │
                  Android Canvas + StaticLayout
                  (full BiDi/RTL support)
                          │
                  576×136 ARGB Bitmap
                          │
                  BitmapJavaUtils.convertBitmapTo1BitBmpBytes()
                          │
                  1-bit BMP byte array
                          │
                  G1.displayBitmapImage(bmpData)
                          │
                  ┌───────┴──────┐
                  │              │
            invertBmpPixels   createBmpChunks (194-byte chunks)
                  │              │
                  │    sendBmpChunksOptimized() ──→  0x15 packets ──→  Left+Right BLE
                  │              │
                  │    sendBmpEndCommandOptimized() → [0x20, 0x0D, 0x0E]
                  │              │
                  │    sendBmpCrcOptimized()    ──→  [0x16, CRC32 big-endian]
                  │              │
                  └──────────────┘
                                                          │
                                                   BMP displayed on
                                                   both lenses
```

## TouchBar Navigation

```
G1 Glasses                           HebrewNotificationManager
──────────                           ─────────────────────────
Right single tap  (0xF5 0x01 R_)  →  onNextTap()      → next page/notification
Left single tap   (0xF5 0x01 L_)  →  onPreviousTap()  → prev page/notification
Double tap        (0xF5 0x00)     →  onExitTap()       → clear display, exit view
```

## File Structure

### Android Native (Kotlin/Java)

```
mobile/modules/core/android/src/main/java/com/mentra/core/
├── hebrew/
│   ├── HebrewTextRenderer.kt          # Text → 576×136 Bitmap → 1-bit BMP
│   ├── HebrewNotificationManager.kt   # Notification queue + touch navigation
│   └── HebrewDisplayPipeline.kt       # Unified entry point + future feature stubs
├── sgcs/
│   └── G1.java                        # [MODIFIED] Added TouchBar tap forwarding
├── services/
│   └── NotificationListener.kt        # [EXISTING] Captures Android notifications
├── utils/
│   ├── BitmapJavaUtils.java           # [EXISTING] Bitmap → 1-bit BMP conversion
│   └── G1Text.kt                      # [EXISTING] Text chunking for 0x4E protocol
├── CoreManager.kt                     # [MODIFIED] Added Hebrew notification methods
├── CoreModule.kt                      # [MODIFIED] Exposed Hebrew functions to JS
└── Bridge.kt                          # [EXISTING] Native ↔ JS event bridge
```

### React Native / TypeScript

```
mobile/
├── modules/core/src/
│   ├── CoreModule.ts                  # [MODIFIED] Added Hebrew function declarations
│   └── Core.types.ts                  # [MODIFIED] Added HebrewNotificationDisplayedEvent
└── src/app/miniapps/settings/
    ├── main.tsx                        # [MODIFIED] Added "Hebrew on Glasses" nav button
    └── hebrew-glasses.tsx              # [NEW] Phone UI for Hebrew display settings
```

## G1 BMP Protocol (Reference)

### Display: 576×136 pixels, 1-bit monochrome

### Sending steps:
1. **Chunk the BMP** into 194-byte data segments
2. **First packet**: `[0x15, seq, 0x00, 0x1C, 0x00, 0x00, ...194 bytes]`
   - `0x00 0x1C 0x00 0x00` = storage address in glasses memory
3. **Subsequent packets**: `[0x15, seq, ...194 bytes]`
4. **End transfer**: send `[0x20, 0x0D, 0x0E]`, wait for ACK (data[1] == 0xC9)
5. **CRC verification**: compute CRC32 over `[address_bytes + bmp_data]`,
   send `[0x16, crc_b3, crc_b2, crc_b1, crc_b0]` (big-endian)

### Dual BLE:
- G1 has two BLE connections (left arm + right arm)
- Both use Nordic UART service: `6E400001-B5A3-F393-E0A9-E50E24DCCA9E`
- TX (phone→glasses): `6E400002-...`, RX (glasses→phone): `6E400003-...`
- BMP chunks sent to both sides (in parallel in optimized mode)

## Hebrew Text Rendering

- Uses Android's `Canvas` + `StaticLayout` with system fonts
- `StaticLayout` handles BiDi automatically — Hebrew is RTL, Latin is LTR, mixed is correct
- White text on black background (G1 display is green-on-dark)
- Notification layout: app name (small) → title (bold) → body (regular), with pagination
- Threshold: simple average `(R+G+B)/3 < 128` → black pixel, else white
- BMP format: 14-byte file header + 40-byte DIB header + 8-byte color table + pixel data

## Settings (GlassesStore keys)

| Key | Type | Default | Description |
|-----|------|---------|-------------|
| `hebrew_mirroring_enabled` | boolean | true | Master toggle for Hebrew rendering |
| `hebrew_image_for_latin` | boolean | false | Also render non-Hebrew as bitmaps |
| `hebrew_mirror_apps` | string[] | [] | Package names to mirror (empty = all) |

## Build & Run Instructions

### Prerequisites
- Node.js 20+
- Java 17 (JDK)
- Android Studio with SDK 34+
- `bun` package manager (or `npm`)

### Steps

```bash
# 1. Clone and enter the repo
cd MentraOS/mobile

# 2. Install dependencies
bun install

# 3. Generate native project (Expo prebuild)
bunx expo prebuild --platform android --clean

# 4. Connect your Samsung S26 Ultra via USB (enable USB debugging)

# 5. Run on device
bun android
# Or directly:
# cd android && ./gradlew installDebug && cd ..

# 6. In the app:
#    a. Pair your G1 glasses (standard MentraOS pairing flow)
#    b. Go to Settings → Hebrew on Glasses
#    c. Toggle "Mirror Hebrew Notifications" ON
#    d. Grant notification listener permission when prompted
#    e. Use "Test Hebrew Display" to send a test string to the glasses
```

### Quick Test Without Full App

After pairing, you can test from the "Hebrew on Glasses" settings screen:
1. Type any Hebrew text in the test box
2. Tap "Send to Glasses"
3. The text should appear as a rendered bitmap on both lenses

### Troubleshooting

- **Blank display**: Check that the G1 is connected (green indicator in Mentra home)
- **Permission denied**: The app needs Notification Listener permission — go to
  Android Settings → Notifications → Notification access → enable MentraOS
- **CRC fails**: The existing `java.util.zip.CRC32` matches CRC-32/ISO-HDLC (same
  polynomial as Crc32Xz). If issues persist, try the legacy BMP path by changing
  `USE_OPTIMIZED_BITMAP_DISPLAY` to `false` in G1.java

## Future Features (Architectural Hooks)

All future features should use `HebrewDisplayPipeline` as their entry point:

### 1. Navigation Guidance
- **Where**: `com.mentra.core.hebrew.navigation.HebrewNavigationManager`
- **How**: Listen for navigation notifications (Google Maps, Waze), parse
  step-by-step instructions, call `HebrewDisplayPipeline.displayNavigationStep()`
- **Integration**: Register as a notification listener for `com.google.android.apps.maps`

### 2. Live Transcription in Hebrew
- **Where**: `com.mentra.core.hebrew.transcription.HebrewTranscriptionDisplay`
- **How**: Hook into `CoreManager.handlePcm()` → SherpaOnnx → partial/final results
  → `HebrewDisplayPipeline.displayTranscription(text, isFinal)`
- **Note**: Requires a Hebrew ASR model for SherpaOnnx or cloud ASR with Hebrew support

### 3. Even AI Chat in Hebrew
- **Where**: `com.mentra.core.hebrew.ai.HebrewAIChatManager`
- **How**: Intercept Even AI start (0xF5 0x17) in G1.java → capture mic audio via
  existing 0xF1 pipeline → ASR → LLM → render response via BMP pipeline
- **Protocol**: Reuse existing mic data flow, just route LLM response through
  `HebrewDisplayPipeline.displayAIResponse()` instead of 0x4E text

### 4. Hebrew Dashboard
- **Where**: `com.mentra.core.hebrew.dashboard.HebrewDashboardManager`
- **How**: On head-up gesture (0xF5 0x02), render dashboard via
  `HebrewDisplayPipeline.displayDashboard(time, calendarEvent, nowPlaying)`
- **Integration**: Read calendar via Android CalendarContract, media via MediaSession
