# Claude Code Guide — MentraOS G1 Glasses App

## What This Project Is

A customized fork of **MentraOS/mobile** — a React Native (Expo) companion app for **Even Realities G1** smart glasses. Our fork adds Hebrew language support (rendered as 1-bit BMPs since G1 lacks Hebrew fonts), a rich BMP dashboard, and various features the stock Even app provides.

The G1 glasses have a **576x136 pixel monochrome (1-bit) display** accessed via BLE. Content is sent as BMP images.

## Tech Stack

- **Frontend**: React Native + Expo (SDK 52), Expo Router (file-based routing), TypeScript
- **State**: Zustand (JS), `GlassesStore`/`ObservableStore` (Kotlin native persistent store)
- **Native Module**: Expo Modules API — `modules/core/` bridges JS ↔ Android (Kotlin/Java)
- **BLE**: Custom BLE layer in `G1.java` (dual Nordic UART connections to left/right lenses)
- **Build**: Gradle 8.13, Node 24.x, Metro Bundler on port 8081

## Project Structure

```
MentraOS/mobile/
├── src/
│   ├── app/                    # Expo Router screens (file-based routing)
│   │   ├── (tabs)/home.tsx     # Main home screen
│   │   ├── miniapps/settings/  # Settings screens
│   │   │   ├── dashboard-config.tsx  # Dashboard widget settings
│   │   │   ├── position.tsx          # Display height/depth sliders
│   │   │   ├── glasses.tsx           # Device settings (brightness, etc.)
│   │   │   └── hebrew-glasses.tsx    # Hebrew notification settings
│   │   └── miniapps/mirror/mirror.tsx # Glasses display mirror
│   ├── stores/
│   │   ├── settings.ts         # useSetting() hook, SETTINGS constants, JS↔native sync
│   │   ├── display.ts          # useDisplayStore — glasses mirror state
│   │   └── glasses.ts          # useGlassesStore — connection state
│   ├── services/
│   │   └── MantleManager.ts    # Listens for native events, bridges to JS stores
│   └── components/
│       └── mirror/GlassesDisplayMirror.tsx  # Renders BMP mirror on phone
├── modules/core/
│   ├── src/
│   │   ├── CoreModule.ts       # TS type declarations for native module methods
│   │   ├── Core.types.ts       # Event types, status types
│   │   └── index.ts            # Re-exports
│   └── android/src/main/java/com/mentra/core/
│       ├── CoreModule.kt       # Expo module entry — AsyncFunction declarations
│       ├── CoreManager.kt      # Central orchestrator (BLE, features, state)
│       ├── GlassesStore.kt     # Persistent KV store, observers for settings changes
│       ├── Bridge.kt           # Static utils: logging, event emission to JS
│       ├── ObservableStore.kt  # Generic observable KV store
│       ├── sgcs/
│       │   ├── G1.java         # BLE communication with G1 glasses (THE critical file)
│       │   ├── SGCManager.kt   # Device type manager
│       │   └── Simulated.kt    # Simulated glasses for testing
│       ├── dashboard/
│       │   ├── DashboardManager.kt      # Orchestrates dashboard (activate, cycle, refresh)
│       │   ├── DashboardRenderer.kt     # Renders 576x136 1-bit BMP (Canvas drawing)
│       │   ├── DashboardDataProvider.kt # Aggregates data from all providers
│       │   └── providers/
│       │       ├── WeatherProvider.kt   # Open-Meteo API
│       │       ├── StocksProvider.kt    # Finnhub API
│       │       ├── NewsProvider.kt      # RSS feeds
│       │       ├── HealthProvider.kt    # Android Health Connect (Samsung Health)
│       │       ├── CalendarDataProvider.kt  # Android CalendarContract
│       │       └── NowPlayingProvider.kt    # MediaSessionManager
│       ├── hebrew/
│       │   ├── HebrewTextRenderer.kt        # Renders Hebrew text to 1-bit BMP
│       │   ├── HebrewNotificationManager.kt # Notification queue, display, auto-dismiss
│       │   └── HebrewDisplayPipeline.kt     # Simple text-to-BMP helper
│       ├── ai/
│       │   ├── AIChatManager.kt    # AI assistant (voice → LLM → display)
│       │   ├── GeminiClient.kt     # Google Gemini API
│       │   └── GroqClient.kt       # Groq Llama API
│       ├── navigation/
│       │   ├── NavigationManager.kt  # Turn-by-turn navigation
│       │   ├── NavigationRenderer.kt # Renders nav instructions to BMP
│       │   └── MapRenderer.kt       # Renders map tiles to BMP
│       ├── services/
│       │   ├── NotificationListener.kt # Android NotificationListenerService
│       │   └── Foreground.kt           # Foreground service for BLE persistence
│       └── utils/
│           └── BitmapJavaUtils.java    # Bitmap → 1-bit BMP conversion
└── android/                    # Gradle project, app-level build config
    └── app/build.gradle
```

## Critical Architecture Details

**Read first:** `docs/STATUS.md`, `docs/PRODUCTION_PLAN.md`, `docs/REVIEW_2026-12.md` and
`.claude/skills/g1-display/SKILL.md` (repo root). Protocol facts proven on our glasses go in
`docs/FIRMWARE_FACTS.md`; byte-level notes with sources are in `docs/research/G1_PROTOCOL_NOTES.md`.

### Display model (corrected 2026-12)
- The firmware shows **one screen at a time** (screen id via `0x39`): idle `00`, dashboard `06`,
  bitmap `07`, teleprompter `09`, navigation `0A`, Even AI text `10`, … There are no independent
  "text" and "BMP" layers. `0x18` leaves the current screen.
- **BMP:** `0x15` chunks (194 bytes, chunk 0 carries address `00 1C 00 00`) → `20 0D 0E` (expect
  `20 C9`) → `16 <crc32>` (byte 5 `C9`). Every BMP is a write to the glasses' flash.
- **Text `0x4E`** opens the Even AI text screen; it has no Hebrew glyphs. Never send blank text to
  clear (it causes the "Even AI is listening" flash): clear with `0x18` only.
- **Height/depth `0x26 … 02`** applies to native firmware screens. Our BMPs get height via padding
  and (experimentally) depth via per-eye horizontal disparity, never by scaling.
- Most newer commands carry a u16 **little-endian** length in bytes 1–2 that the firmware checks.

### Code paths (must use)
- `display/DisplayArbiter.kt`: the only way to show anything. Owners by priority
  (NOTIFICATION > SYSTEM > NAVIGATION > AI/TELEPROMPTER/CAPTIONS/TRANSLATE/QUICKNOTE > CLOUD >
  DASHBOARD); frames coalesce, captions are throttled, identical BMPs are skipped; taps and head
  gestures are routed to the owner. Features call `claim/submit/release`, never `displayBitmapImage()`.
- `sgcs/g1/G1Transport.kt`: the only BLE writer. One writer thread per lens, every write waits for
  its callback, replies are correlated per side + command, BMP success = `C9` from both lenses,
  reset + one retry on failure.
- `sgcs/g1/G1Debug.kt` + phone screen Developer Settings → **G1 Debug**: raw TX/RX ring, F5 events,
  BMP stats, flash writes per hour, raw command sender, BMP stress test (phase 1 gate).

### BLE Connection
- Two connections (left and right lens), Nordic UART. Right lens is master. Display content is not
  relayed between lenses: send to both.

### Settings Sync
- JS `useSetting(SETTINGS.xxx.key)` ↔ native `GlassesStore.get("core", "xxx")` for keys listed in
  `CORE_SETTINGS_KEYS` (`src/stores/settings.ts`), pushed by `MantleManager` via `CoreModule.update`.
- `GlassesStore.kt` observers react to changes (brightness, height/depth, navigation toggles).

### Dashboard
- `DashboardManager` is the lowest-priority display owner: shown on head-up when nobody else owns the
  screen, released on head-down or double tap. It never draws with the head down.
- Network data (weather, stocks, news, health) is fetched on its own thread into caches;
  rendering only reads caches.

### Notifications and navigation
- `HebrewNotificationManager`: owner NOTIFICATION; auto-dismiss returns the screen to the previous
  owner (or clears). Tap = next/prev page, double tap = dismiss.
- Google Maps / Waze notifications go to `NavigationManager` through a dedicated path in
  `NotificationListener` (they used to be blocked by the "google" system-package filter).
  The card is driven by the notification (no GPS needed); GPS trail is optional.

## Build & Deploy Commands

Repo lives at `C:\g1\repo` (outside OneDrive: sync load + Windows path-length limits). Tools in
`C:\g1\tools` (JDK 17, Android SDK, scrcpy); `JAVA_HOME`, `ANDROID_HOME`, `ADB` and `PATH` are set
for the user. Git Bash:

```bash
# Debug build (arm64 only), log in C:/g1/tools/build.log
/c/g1/tools/scripts/build-debug.sh
# JVM unit tests (transport, arbiter, parser, BMP tools)
cd MentraOS/mobile/android && ./gradlew :core:testDebugUnitTest
# TypeScript
cd MentraOS/mobile && bun run compile
# Install + Metro
adb install -r MentraOS/mobile/android/app/build/outputs/apk/debug/app-debug.apk
adb reverse tcp:8081 tcp:8081
cd MentraOS/mobile && bun expo start --port 8081
# Logs
adb logcat -s ReactNativeJS:I G1RAW:V
adb shell am force-stop com.mentra.mentra
```

Regenerating `android/` (`bun expo prebuild --platform android`) needs `MentraOS/mobile/.env`
(copy of `.env.example`) and a `google-services.json` (a local placeholder is fine). Both are
gitignored.

## Coding Conventions

- Kotlin for new native code. Java only for existing files (G1.java, BitmapJavaUtils.java).
- TypeScript for all JS/React Native code.
- No emoji in text rendered to 1-bit BMP — use Canvas shapes or plain ASCII.
- Default height=5, default depth=5 everywhere (consistency matters).
- All glasses output through `DisplayArbiter`; all BLE writes through `G1Transport`.
- Before relying on any protocol detail marked VERIFY, prove it with logs and record it in `docs/FIRMWARE_FACTS.md`.
- All BMP content is 576x136 pixels. Never change this.
- Log with `Bridge.log("TAG: message")` in Kotlin/Java.
- Settings keys follow `dashboard_xxx` pattern for dashboard, `hebrew_xxx` for notifications.
- New CoreModule methods: declare in `CoreModule.kt` (Kotlin), add type in `CoreModule.ts` (TS).

## Environment Variables (.env.local)

```
EXPO_PUBLIC_FINNHUB_API_KEY=xxx
EXPO_PUBLIC_GEMINI_API_KEY=xxx
EXPO_PUBLIC_GROQ_API_KEY=xxx
EXPO_PUBLIC_STOCK_TICKERS=NVDA,GOOGL
EXPO_PUBLIC_WEATHER_CITY=Kiryat Ata
EXPO_PUBLIC_WEATHER_LAT=32.8093
EXPO_PUBLIC_WEATHER_LON=35.1063
```

## Known Issues / Gotchas

1. **"release to finish recording"**: a left long press (`F5 17`) starts the firmware's Even AI flow. Disable the long-press action (`26 06 00 <seq> 07 00`, VERIFY) if the app does not use Even AI, or follow the official handshake. `clearDisplay()` now sends `0x18` only.
2. **Metro port conflicts** — Kill existing process on 8081 before starting Metro.
3. **PowerShell `&&`** — Not valid in PS. Use `;` for sequential commands.
4. **GlassesStore type casting** — Always use `(as? Number)?.toInt()` not `as? Int` for numeric settings (JS sends Double).
5. **1-bit BMP rendering**: draw with anti-aliasing OFF (`HebrewTextRenderer.crispTextPaint`), pure black on white, medium/bold weight, `FIRSTSTRONG_RTL` for Hebrew. Anti-aliased grey edges break thin Hebrew strokes at the 128 threshold.

## Dead Buttons & Non-Functional UI (MUST FIX)

Many screens have buttons/toggles that do nothing. See `todo.md` for full list. Key ones:

- **Navigation Start button** (`navigation-config.tsx` ~line 175) — no onPress handler at all
- **Navigation map preview** — placeholder text, no live map
- **Navigation destination fields** — static text, no search/picker
- **Navigation travel mode** — local state only, never reaches native
- **Translate tile** → routes to `local.tsx` WebView → fails without LMA bundle → shows fallback message
- **QuickNote tile** → same issue (missing LMA bundle)
- **Teleprompter tile** → same issue
- **Transcribe tile** → same issue
- **AI "Hey Even" toggle** (`ai-config.tsx`) — useState only, no CoreModule call
- **AI Reading speed** — static, non-interactive display
- **Home notification badge** — hardcoded "2", not real count
- **Device info "Unpair"** — actually disconnects, doesn't unpair
- **Layout settings** — dummy masonry with console.log
- **Voice control** — dead imports, inert "Learn More" text

The pattern for fixes: 4 tiles (Translate, QuickNote, Teleprompter, Transcribe) route to `/applet/local` which needs LMA HTML bundles that don't exist. The fix for each is to build a proper React Native screen and route there instead. The native managers already exist (`QuickNoteManager.kt`, `TeleprompterManager.kt`, `TranslateHebrewBridge.kt`).
