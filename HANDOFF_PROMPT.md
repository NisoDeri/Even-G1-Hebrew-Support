# Composer Handoff — G1 Glasses Custom Dashboard Debugging

## Your Task
You are helping debug a custom dashboard and display system for **Even Realities G1 AR glasses** built on top of MentraOS (a React Native / Expo app with native Android modules). The user has been dealing with persistent display bugs. **ALWAYS check ADB logs before making changes — never trust descriptions alone.** The device serial is `R5GL24C51BK`.

## Critical Debugging Commands
```bash
# Get app PID
adb -s R5GL24C51BK shell pidof com.mentra.mentra

# Clear + capture logs (replace PID)
adb -s R5GL24C51BK logcat -c
# wait for user to reproduce the issue
adb -s R5GL24C51BK logcat -d --pid=<PID> -s "ReactNativeJS:I"

# Build and install
cd c:\Users\nissi\Desktop\Glasses\MentraOS\mobile\android
.\gradlew.bat assembleDebug
adb -s R5GL24C51BK install -r "c:\Users\nissi\Desktop\Glasses\MentraOS\mobile\android\app\build\outputs\apk\debug\app-debug.apk"

# Restart app (PowerShell — no && operator!)
adb -s R5GL24C51BK shell am force-stop com.mentra.mentra
adb -s R5GL24C51BK shell am start -n com.mentra.mentra/.MainActivity
```

---

## Architecture Overview (How the Display Actually Works)

### The G1 Display Has TWO Independent Layers

The G1 glasses have **two separate display layers** on the same physical micro-display:

1. **Native Text Layer** — Controlled by text commands (0x4E). Used by the stock MentraOS/Even firmware dashboard. Responds to the **0x26 position command** (height + depth).

2. **BMP Overlay Layer** — Controlled by BMP commands (0x15 start, 0x20 data chunks, 0x16 end + CRC). Overlays the text layer. **Does NOT respond to the 0x26 position command.** Always renders at a fixed hardware position. Cleared with 0x18.

Our custom dashboard uses the **BMP overlay layer**. This means:
- **The 0x26 command (height/depth) physically cannot move our BMP dashboard.** It only moves the native text layer.
- To simulate height changes, we adjust **padding within the 576×136 BMP** before sending it.
- **Depth cannot be changed for BMP overlays at all** — it's a hardware limitation.

### Data Flow: Dashboard Display

```
Head-Up Gesture
  → G1.java receives BLE event (0xF5 01 01)
  → CoreManager.kt dispatches to DashboardManager.onHeadUp()
  → DashboardManager.refreshAndDisplay()
      → Checks screen_disabled flag (skip if true)
      → DashboardDataProvider.collectData() (time, battery, calendar, stocks, weather, etc.)
      → DashboardRenderer.render(data) → renders to Android Canvas → converts to 1-bit BMP bytes
         → getTopPad() reads dashboard_height from GlassesStore, maps to pixel offset (8-56px)
      → G1.displayBitmapImage(bmpData) → splits into 194-byte chunks → sends via BLE
      → Bridge.emitBitmapToMirror(bmpData, "dashboard") → sends base64 to JS for mirror display
```

### Data Flow: Settings (Position) Screen

```
User navigates to position.tsx
  → useFocusEffect sets screen_disabled=true via useSetting()
  → GlassesStore observer fires → clearDisplay() → sends 0x18 (clear BMP) + text clear
  → BMP overlay gone → firmware's native text dashboard becomes visible
  → User adjusts height/depth sliders
     → GlassesStore observer fires → sends 0x26 to G1 (moves native text layer)
     → screen_disabled=true → does NOT re-render our BMP (correct: lets firmware preview)
  → User navigates back
     → useFocusEffect cleanup sets screen_disabled=false
     → GlassesStore observer fires:
        1. Sends 0x26 with current height/depth
        2. Calls DashboardManager.refreshNow() → re-renders BMP with new getTopPad() value
```

### Data Flow: Mirror (JS Side)

```
Native BMP rendered → Bridge.emitBitmapToMirror(bmpData, viewName)
  → CoreModule sends "display_event" to JS (registered in CoreModule.kt Events block)
  → MantleManager.ts receives event → calls useDisplayStore.setNativeBmpEvent()
  → GlassesDisplayMirror.tsx reads currentEvent.layout (layoutType="bitmap_view", data=base64)
  → Canvas renders BMP with green tint (#00ff88)
```

### Key Files

| File | Role |
|------|------|
| `modules/core/android/src/main/java/com/mentra/core/CoreManager.kt` | Central orchestrator. Handles G1 ready, sendCurrentState(), displayEvent() |
| `modules/core/android/src/main/java/com/mentra/core/GlassesStore.kt` | Persistent settings store + observers for brightness, height, depth, screen_disabled |
| `modules/core/android/src/main/java/com/mentra/core/dashboard/DashboardManager.kt` | Singleton managing periodic refresh (30s), head-up/down, touch events |
| `modules/core/android/src/main/java/com/mentra/core/dashboard/DashboardRenderer.kt` | Renders dashboard to 576×136 1-bit BMP via Android Canvas |
| `modules/core/android/src/main/java/com/mentra/core/dashboard/DashboardDataProvider.kt` | Collects time, battery, calendar, stocks, weather, news data |
| `modules/core/android/src/main/java/com/mentra/core/hebrew/HebrewNotificationManager.kt` | Hebrew notification BMP rendering + display (has isSending debounce) |
| `modules/core/android/src/main/java/com/mentra/core/hebrew/HebrewTextRenderer.kt` | Renders Hebrew text to 576×136 BMP using Canvas + StaticLayout |
| `modules/core/android/src/main/java/com/mentra/core/sgcs/G1.java` | Low-level BLE: displayBitmapImage(), clearDisplay(), setDashboardPosition() |
| `modules/core/android/src/main/java/com/mentra/core/Bridge.kt` | Native→JS event bridge. emitBitmapToMirror() |
| `modules/core/android/src/main/java/com/mentra/core/CoreModule.kt` | Expo module: declares events including "display_event" |
| `src/app/miniapps/settings/position.tsx` | Position settings UI. Sets screen_disabled on focus/blur |
| `src/stores/display.ts` | Zustand store for mirror state (nativeBmpActive, currentEvent) |
| `src/components/mirror/GlassesDisplayMirror.tsx` | React Native mirror component, renders BMP via Canvas |
| `src/services/MantleManager.ts` | JS-side event listener for display_event from native |

---

## PERSISTENT BUGS (Still Not Fixed)

### Bug 1: "Glasses go crazy" when entering device settings from home screen
**User report:** Pressing the brightness/settings button on the home screen causes the glasses display to flash between our dashboard and the stock Even dashboard.

**What logs show:**
- When position.tsx gains focus, `screen_disabled=true` is set → `clearDisplay()` fires → our BMP cleared
- The stock firmware dashboard (native text layer) becomes visible
- While `screen_disabled=true`, `refreshAndDisplay()` correctly skips
- BUT: there may be race conditions with `sendCurrentState()` or cloud `displayEvent()` calls that push text to the native layer before clearDisplay

**Key log patterns to look for:**
```
SETTINGS: SET: screen_disabled = true       ← enters position settings
G1: clearDisplay()                          ← clears our BMP
DashboardMgr: refreshAndDisplay() skipped   ← good, periodic refresh blocked
MAN: displayEvent() skipped                 ← good, cloud event blocked
SETTINGS: SET: screen_disabled = false      ← exits position settings
G1: Sending dashboard position              ← 0x26 re-applied
G1: BMP display completed                   ← our BMP restored
```

**What to investigate:**
- Is `screen_disabled` getting stuck as `true` across app sessions? (DashboardManager.activate() now clears it, but verify)
- Are there OTHER code paths that call `sendCurrentState()` or push text to the display while `screen_disabled=true`?
- The `displayEvent()` guard checks `dashboardManager?.isFeatureActive` but `isFeatureActive` remains `true` even during screen_disabled. The skip condition is `isCurrentlyDisplaying || hUp` — if `isCurrentlyDisplaying` was set to false by clearDisplay, the guard may let cloud events through.

### Bug 2: Height/depth settings have NO visible effect on our BMP dashboard
**User report:** Changing height and depth in position settings doesn't change how our dashboard appears on the glasses. The stock firmware dashboard (visible during settings) DOES respond to changes, but when exiting settings and our BMP returns, it looks the same.

**What the code does:**
- `DashboardRenderer.getTopPad()` reads `dashboard_height` from GlassesStore and maps it:
  - height=0 → 56px padding (content pushed down)
  - height=4 (default) → 32px padding
  - height=8 → 8px padding (content near top)
- When `screen_disabled` goes from true to false, `GlassesStore` observer calls `dashMgr.refreshNow()`
- `refreshNow()` → `refreshAndDisplay()` → renders BMP with updated `getTopPad()`

**What to investigate:**
1. **Is `getTopPad()` actually returning different values?** Add a `Bridge.log()` inside `getTopPad()` to print the height value and computed pad.
2. **Is `refreshNow()` actually being called after settings exit?** Check if the `screen_disabled=false` handler in GlassesStore actually triggers. Look for this log sequence:
   ```
   SETTINGS: SET: screen_disabled = false
   MANTLE: Core status changed  { screen_disabled: false }
   G1: setDashboardPosition()
   G1: BMP display completed    ← if this appears, BMP was re-sent
   ```
3. **Is the BMP CRC changing between renders?** Same CRC = same image = padding didn't change. Different CRC = image changed.
4. **GlassesStore.get() might be returning stale data.** The `getTopPad()` function reads `GlassesStore.get("core", "dashboard_height")` at render time. If the observer for `screen_disabled=false` fires before the height value is committed to the store, it could read the old height.
5. **Race condition:** The `screen_disabled=false` observer fires `refreshNow()` synchronously. But `refreshAndDisplay()` runs on a `scheduler.execute{}` (different thread). By the time the render happens, does it pick up the new height?

**Concrete test:** Add this to `DashboardRenderer.render()`:
```kotlin
fun render(data: DashboardData): ByteArray? {
    val pad = getTopPad()
    Bridge.log("DashboardRenderer: rendering with topPad=$pad (height=${(GlassesStore.get("core", "dashboard_height") as? Number)?.toInt()})")
    // ... rest of render
}
```
Then have the user change height from 4 to 0, exit settings, and check if the log shows the new pad value.

### Bug 3: Depth has no effect (hardware limitation)
**Root cause:** The 0x26 command only affects the G1's native text layer. BMP overlays render at a fixed hardware depth. This is a confirmed hardware limitation — there is no BLE command to change BMP overlay depth.

**Possible workarounds (none implemented yet):**
- Scale content within the BMP to simulate depth (smaller text = appears farther). Would need to render to a smaller canvas then center it in 576×136.
- Accept the limitation and remove the depth slider from position.tsx, or add a note explaining it only works in preview mode.

### Bug 4: Mirror display
The mirror was showing padding that cropped numbers. This was fixed by removing `leftPadding=29` and `topPadding=21` in `GlassesDisplayMirror.tsx`. Verify this is actually working now.

---

## How to Read Log Patterns

### Healthy head-up → dashboard display:
```
G1: HEAD UP MOVEMENT DETECTED
G1: Inverted BMP pixels: 9792 bytes processed
G1: Starting OPTIMIZED BMP display process
G1: Creating 51 chunks from 9854 bytes
G1: Sending 51 chunks using OPTIMIZED method
G1: BMP display completed in ~470ms
```

### Unhealthy — BLE saturation (notification loop, previously fixed):
```
G1: Starting OPTIMIZED BMP display process
writeCharacteristic() - prior command is not finished    ← BLE flooded
G1: Starting OPTIMIZED BMP display process               ← another BMP immediately
writeCharacteristic() - prior command is not finished    ← still flooded
```
If you see `writeCharacteristic() - prior command is not finished` in rapid succession, something is sending BMPs in a tight loop.

### Settings flow:
```
NAV: push(), '/miniapps/settings/position'
SETTINGS: SET: screen_disabled = true
G1: clearDisplay()                              ← our BMP cleared, firmware shows
SETTINGS: SET: dashboard_height = X
GlassesStore: Position change -> height=X, depth=Y
G1: Sending dashboard position => Height: X     ← 0x26 sent to firmware
NAV: goBack()
SETTINGS: SET: screen_disabled = false
G1: setDashboardPosition()                      ← 0x26 re-applied
G1: BMP display completed                       ← our BMP re-rendered
```

---

## Project Phases (User's Roadmap)

### Phase 1 — Rich Dashboard (CURRENT — partially working)
Two-column BMP dashboard with time, date, battery, calendar, now playing (left) and configurable widget (stocks/weather/news) on right. Periodic 30s refresh. TouchBar left/right cycles widgets.

### Phase 1.5 — Enhanced Notifications (working but has had issues)
Hebrew notification BMP rendering with multi-language support, word wrapping, page navigation.

### Phase 2 — AI Assistant
Gemini Pro / Groq Llama 3.3 with zero-cost APIs. Sherpa-ONNX for ASR.

### Phase 3 — Navigation
Turn-by-turn with map sketch rendered as BMP. Overpass API for map data, parsing from Google Maps/Waze.

### Phase 4 — Teleprompter, QuickNote, Translate
All with Hebrew support. Translate page currently loads a WebView (was blank, partially fixed).

### Phase 5 — App UI
Restyle the phone app to look like the Even app. Custom themes, G1 status home screen.

---

## Environment
- **Windows 10**, PowerShell (no `&&` — use `;` to chain commands)
- **React Native / Expo** with native Android modules (Kotlin + Java)
- **Gradle 8.13** (downgraded from 9.0 for compatibility)
- **Metro bundler** on port 8081: `npx expo start` (run in `MentraOS/mobile`)
- **ADB reverse**: `adb -s R5GL24C51BK reverse tcp:8081 tcp:8081` (needed for JS bundle)
- Build: `.\gradlew.bat assembleDebug` from `MentraOS/mobile/android`

## Workspace
`c:\Users\nissi\Desktop\Glasses\MentraOS\mobile\`
