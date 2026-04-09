# Implementation Plan — G1 Glasses App

## Current State (March 2026)

Working features: BLE pairing, rich BMP dashboard, Hebrew notifications, widget system (Health, Stocks, News, Notes), auto-cycling, TouchBar navigation, display height/depth adjustment, head gesture handling.

Many UI screens have **dead buttons, placeholder content, or missing wiring**. This plan covers fixing all of them.

## Sprint 1: Fix Dead Buttons & Non-Functional UI

### 1.1 Navigation Screen — Make It Actually Work
**File**: `src/app/miniapps/settings/navigation-config.tsx`

**Current state**: Toggle works, everything else is placeholder.

**Implementation**:
1. Add destination input — simple TextInput where user pastes a Google Maps URL or types an address
2. Wire the "Start" button:
   ```typescript
   onPress={async () => {
     try {
       await CoreModule.activateNavigation()
       // Parse destination, start route
       Toast.show({type: "success", text1: "Navigation started"})
     } catch { ... }
   }}
   ```
3. Wire travel mode to native:
   ```typescript
   // When user selects Walking/Cycling/Driving
   CoreModule.setNavigationMode(mode)  // Add this AsyncFunction to CoreModule.kt
   ```
4. Add Google Maps/Waze launch intents — use `Linking.openURL()`:
   ```typescript
   onPress={() => Linking.openURL(`google.navigation:q=${destination}&mode=w`)}
   onPress={() => Linking.openURL(`waze://?q=${destination}`)}
   ```
5. Map preview: call native to get current map BMP, display it
   - `CoreModule.getNavigationMapPreview()` → returns base64 BMP
   - Display with `<Image source={{uri: 'data:image/bmp;base64,...'}} />`

**Native side** (`NavigationManager.kt`, `MapRenderer.kt`):
- `setNavigationMode(mode: String)` — store preference
- `getMapPreview()` → render current route map as BMP, return base64
- `startNavigation(destination: String)` — parse destination, begin turn-by-turn

### 1.2 Translate — Build Inline UI
**Files**: Create `src/app/miniapps/settings/translate-screen.tsx`, update `home.tsx` routing

**Current state**: Routes to local.tsx WebView which fails without LMA bundle.

**Implementation**:
1. Create a proper React Native screen with:
   - Source language picker (auto-detect, English, Hebrew)
   - Target language picker (English, Hebrew, Arabic, Russian)
   - TextInput for source text
   - "Translate" button
   - Result display area
   - "Send to Glasses" button → calls `CoreModule.displayTranslation(source, translated, srcLang, tgtLang)`
2. Translation API — use **LibreTranslate** (free, self-hostable, or public instances):
   ```typescript
   const res = await fetch('https://libretranslate.de/translate', {
     method: 'POST',
     body: JSON.stringify({ q: text, source: 'auto', target: 'he' }),
     headers: {'Content-Type': 'application/json'}
   })
   ```
3. Update home.tsx tile to route to the new screen instead of `/applet/local`

### 1.3 QuickNote — Build Proper Screen
**File**: Create `src/app/miniapps/settings/quicknote-screen.tsx`

**Current state**: Routes to local.tsx which fails without LMA bundle. Native `QuickNoteManager.kt` exists.

**Implementation**:
1. Screen with:
   - TextInput for new note
   - "Save" button → `CoreModule.addQuickNote(text)`
   - "Send to Glasses" → `CoreModule.displayNotesOnGlasses()`
   - Scrollable list of saved notes from `CoreModule.getQuickNotes()`
   - "Clear All" → `CoreModule.clearQuickNotes()`
2. Update home.tsx tile to route here

### 1.4 Teleprompter — Build Proper Screen
**File**: Create `src/app/miniapps/settings/teleprompter-screen.tsx`

**Current state**: Routes to local.tsx which fails. Native `TeleprompterManager.kt` exists.

**Implementation**:
1. Screen with:
   - Large TextInput / paste area for script text
   - Speed slider (WPM)
   - Auto-scroll toggle
   - "Start" → `CoreModule.startTeleprompter(text, autoScroll, speed)`
   - "Stop" → `CoreModule.stopTeleprompter()`
   - "Next" / "Previous" page buttons
2. Update home.tsx tile to route here

### 1.5 AI Config — Wire Dead Toggles
**File**: `src/app/miniapps/settings/ai-config.tsx`

1. **Voice wake-up toggle (line ~147-161)**: 
   - Either add `CoreModule.setAIVoiceWake(enabled)` (add AsyncFunction to CoreModule.kt + CoreModule.ts)
   - Or remove the toggle with a comment explaining it's not supported on G1
2. **Reading speed bar (line ~163-188)**:
   - Replace static bar with `Slider` from `@react-native-community/slider`
   - Wire: `onValueChange={(v) => CoreModule.setAIReadingSpeed(v)}`
   - Or remove if not meaningful for BMP display (BMP shows all text at once)

### 1.6 Home Screen — Fix Hardcoded Values
**File**: `src/app/(tabs)/home.tsx`

1. **Notification badge (line ~188-195)**: Replace hardcoded "2" with real count:
   ```typescript
   const [notifCount, setNotifCount] = useState(0)
   useEffect(() => {
     CoreModule.getHebrewNotificationQueue().then(q => setNotifCount(q?.length ?? 0))
   }, [])
   ```
2. **Silent mode (line ~301-305)**: Verify `CoreModule.toggleSilentMode` exists. If not, implement it or remove button.

### 1.7 Device Info — Fix Misleading UI
**File**: `src/app/miniapps/settings/device-info.tsx`

1. **Version rows (line ~70-73)**: Remove `showChevron` from read-only info rows
2. **Unpair button (line ~79-90)**: Change `CoreModule.disconnect()` to `CoreModule.forget()`, or rename to "Disconnect"

### 1.8 Clean Up Dead Code
- **`voice-control.tsx`**: Remove unused `voiceWakeUp` state and `Switch` import. Make "Learn More" a `TouchableOpacity` linking to docs.
- **`layout.tsx`**: Remove dummy masonry items. Either implement real layout settings or hide the route.
- **`test/mini-app.tsx`**: Fix or delete.
- **`package/[packageName].tsx`**: Add loading spinner.
- **`notifications.tsx`**: Fix TODO, fix blocklist refresh logic.

## Sprint 2: Dashboard & Display Polish

### 2.1 Depth Perception Improvement
**File**: `DashboardRenderer.kt` (`applyDepthScale`), `HebrewTextRenderer.kt`

Research & implement:
- Option A: **Perspective warp** — apply slight Matrix transform (top wider, bottom narrower for "far")
- Option B: **Brightness gradient** — farther = use `Color.DKGRAY` instead of `Color.BLACK`
- Option C: **Accept limitation** — rename "Distance" to "Display Size" in UI
- Test each option and pick the best looking one

### 2.2 Calendar Text Handling
**File**: `DashboardRenderer.kt` (`drawLeftColumn`)
- Allow 2 lines max for calendar events
- Ellipsize long text with `TextUtils.TruncateAt.END`
- If BOTH calendar AND now playing: reduce each to 1 line

### 2.3 Mirror Fix
**Files**: `Bridge.kt`, `GlassesDisplayMirror.tsx`, `MantleManager.ts`, `display.ts`
- Trace the event chain step by step
- Add debug logging at each stage
- Fix any bitmap dimension mismatches

### 2.4 App Icons in Notifications
**File**: `HebrewTextRenderer.kt` (`renderNotificationV2`)
```kotlin
private fun drawAppIcon(canvas: Canvas, packageName: String, x: Float, y: Float, size: Float) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 1.5f }
    when {
        "whatsapp" in packageName -> {
            // Phone handset shape
            canvas.drawRoundRect(RectF(x+2, y+2, x+size-2, y+size-2), 3f, 3f, p)
            // receiver at top
            p.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(x+4, y+3, x+size-4, y+6), 2f, 2f, p)
        }
        "instagram" in packageName -> {
            // Camera/square with circle
            canvas.drawRoundRect(RectF(x+1, y+1, x+size-1, y+size-1), 3f, 3f, p)
            canvas.drawCircle(x+size/2, y+size/2, size*0.25f, p)
        }
        "telegram" in packageName -> {
            // Paper plane triangle
            val path = Path()
            path.moveTo(x+1, y+size/2)
            path.lineTo(x+size-1, y+2)
            path.lineTo(x+size*0.6f, y+size-2)
            path.close()
            canvas.drawPath(path, p)
        }
        else -> {
            // Default: envelope
            canvas.drawRect(x+1, y+3, x+size-1, y+size-3, p)
            canvas.drawLine(x+1, y+3, x+size/2, y+size/2, p)
            canvas.drawLine(x+size-1, y+3, x+size/2, y+size/2, p)
        }
    }
}
```

## Sprint 3: Health & Permissions

### 3.1 Health Connect Permission Flow
**Files**: `HealthProvider.kt`, `CoreModule.kt`, `dashboard-config.tsx`

1. In `CoreModule.kt`, add:
   ```kotlin
   AsyncFunction("requestHealthPermissions") {
       val contract = PermissionController.createRequestPermissionResultContract()
       // Launch permission request via Activity
   }
   ```
2. In dashboard-config.tsx, add button in Health widget expanded section:
   ```typescript
   <TouchableOpacity onPress={() => CoreModule.requestHealthPermissions()}>
     <Text>Grant Health Permissions</Text>
   </TouchableOpacity>
   ```

### 3.2 Real-time Workout Tracking (later)
- New `WorkoutProvider.kt`
- Use `ExerciseClient` from Health Connect
- Dedicated workout display mode on glasses

## Sprint 4: AI & Voice

### 4.1 Fix AI Recording Conflict
- Intercept 0xF5 0x17 in G1.java
- Either: send stop command back, or immediately overlay our BMP
- Key file: `G1.java` (line ~613-626)

### 4.2 AI Response Pagination
- Long LLM responses → split into pages
- Use HebrewTextRenderer multi-page support
- TouchBar right/left to navigate pages

## Sprint 5: Navigation Implementation

### 5.1 Destination Input
- Parse Google Maps share URLs: extract lat/lon from URL params
- Parse Waze links similarly
- Manual address input with geocoding (free: Nominatim OpenStreetMap)

### 5.2 Turn-by-Turn Display
- NavigationParser.kt extracts step-by-step instructions
- NavigationRenderer.kt draws arrow + instruction text as BMP
- Update on GPS position change

### 5.3 Map Rendering
- Overpass API for road network data
- MapRenderer.kt draws roads, current position, route highlight
- Small map on normal view, full-width on head-up

## File Change Checklist (for any new feature)

- [ ] Kotlin implementation in `modules/core/android/src/main/java/com/mentra/core/`
- [ ] If exposing to JS: Add `AsyncFunction` in `CoreModule.kt`
- [ ] If exposing to JS: Add type declaration in `CoreModule.ts` (the `declare class CoreModule` section)
- [ ] If new event: Register in `CoreModule.kt` `Events` block AND `Core.types.ts`
- [ ] If new setting: Add to `SETTINGS` in `stores/settings.ts`, add observer in `GlassesStore.kt`
- [ ] If new dependency: Add to `modules/core/android/build.gradle`
- [ ] If new permission: Add to `modules/core/android/src/main/AndroidManifest.xml`
- [ ] If new screen: Create in `src/app/miniapps/settings/` or appropriate route folder
- [ ] Update routing in home.tsx if changing where a tile navigates
- [ ] Build: `.\gradlew.bat assembleDebug` in `android/` directory
- [ ] Install: `adb -s R5GL24C51BK install -r android/app/build/outputs/apk/debug/app-debug.apk`
- [ ] Metro: `npx expo start --port 8081` (JS-only changes don't need native rebuild)
