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

### G1 Display Protocol
- **BMP send**: Command sequence `0x15` (start) → `0x20` (data chunks, 194 bytes each with CRC32-XZ) → `0x16` (end)
- **BMP exit**: `0x18` — clears BMP overlay
- **Text send**: `0x4E` — sends text to native firmware text layer (no Hebrew support)
- **Position**: `0x26` — sets height/depth of native text layer ONLY (does NOT affect BMPs)
- **Display size**: 576x136 pixels, 1-bit monochrome (black on white). File format: BMP with headers.

### Two Display Layers
The G1 has TWO independent display layers:
1. **Native text layer** — controlled by `0x4E` text commands, positioned by `0x26`. This is what the stock Even firmware uses.
2. **BMP overlay** — controlled by `0x15/0x20/0x16` BMP commands. Sits ON TOP of the text layer. Position is fixed (always at 0,0 of display).

Our app uses the BMP overlay for everything (dashboard, notifications, navigation). We simulate height/depth by adjusting content position WITHIN the 576x136 bitmap.

### BLE Connection
- G1 glasses have TWO BLE connections: Left lens and Right lens
- Both must receive identical BMP data for both eyes to show the same thing
- Nordic UART Service (NUS) for data transfer
- `sendDataSequentially()` in G1.java handles chunked writes with flow control

### Settings Sync
- JS `useSetting(SETTINGS.xxx.key)` ↔ native `GlassesStore.get("core", "xxx")`
- Changes in JS propagate to native via `CoreModule` methods
- Changes in native propagate to JS via `save_setting` events
- `GlassesStore.kt` has observers that react to setting changes (e.g., height/depth changes trigger dashboard re-render)

### Dashboard System
- `DashboardManager` orchestrates: periodic refresh (30s), auto-cycle widgets (15s/30s), head gestures
- `DashboardDataProvider` aggregates data from all providers into `DashboardData`
- `DashboardRenderer` draws the 576x136 bitmap using Android Canvas
- Layout: Left column (time, date, weather icon+temp, battery, calendar, now playing) | Right column (cycling widget)
- Weather icons are drawn as Canvas shapes (circles, arcs, lines) — NOT emoji/unicode (1-bit BMP can't render them)
- Head-up → show dashboard, Head-down → dismiss (clearBmpDisplay), Double-tap → dismiss, Right tap → next widget, Left tap → prev widget (or next news item in News)

### Notifications
- `HebrewNotificationManager` receives Android notifications via `NotificationListener`
- Renders them as BMP with app name, title, body using `HebrewTextRenderer`
- Auto-dismisses after 10 seconds, then restores dashboard
- Shows regardless of head position (up or down)

## Build & Deploy Commands

```bash
# Build native APK
cd MentraOS/mobile/android && .\gradlew.bat assembleDebug

# Install to phone (Samsung Galaxy device)
adb -s R5GL24C51BK install -r android/app/build/outputs/apk/debug/app-debug.apk

# Port forwarding for Metro
adb -s R5GL24C51BK reverse tcp:8081 tcp:8081

# Start Metro bundler
cd MentraOS/mobile && npx expo start --port 8081 --clear

# Restart app on phone
adb -s R5GL24C51BK shell am force-stop com.mentra.mentra
adb -s R5GL24C51BK shell monkey -p com.mentra.mentra -c android.intent.category.LAUNCHER 1
```

**IMPORTANT**: This is a Windows machine using PowerShell. Use `;` not `&&` to chain commands.

## Coding Conventions

- Kotlin for new native code. Java only for existing files (G1.java, BitmapJavaUtils.java).
- TypeScript for all JS/React Native code.
- No emoji in text rendered to 1-bit BMP — use Canvas shapes or plain ASCII.
- Default height=5, default depth=5 everywhere (consistency matters).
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

1. **"release to finish recording"** — G1 firmware shows this text on the native layer when certain touchbar gestures trigger AI recording (0xF5 0x17). We can't prevent it but we use `clearBmpDisplay()` (0x18 only) instead of `clearDisplay()` (which sends text too) to minimize bleed-through.
2. **Metro port conflicts** — Kill existing process on 8081 before starting Metro.
3. **PowerShell `&&`** — Not valid in PS. Use `;` for sequential commands.
4. **GlassesStore type casting** — Always use `(as? Number)?.toInt()` not `as? Int` for numeric settings (JS sends Double).
5. **1-bit BMP rendering** — Anti-aliasing creates gray pixels that dither unpredictably. Use `Paint.ANTI_ALIAS_FLAG` anyway (better than jagged), but be aware small text < 14px may look rough.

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
