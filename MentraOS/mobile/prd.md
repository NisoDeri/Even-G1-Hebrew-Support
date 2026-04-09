# Product Requirements Document — G1 Hebrew Glasses App

## Vision
A full-featured companion app for Even Realities G1 smart glasses with native Hebrew support, replacing the stock Even app. All text displayed on the glasses is rendered as 1-bit 576x136 BMP images since the G1 firmware lacks Hebrew font support.

## Target User
Israeli user (Hebrew-speaking) wearing Even Realities G1 glasses, paired with a Samsung Galaxy Android phone. Lives in Kiryat Ata, Israel.

## Phases & Features

### Phase 1: Rich Dashboard Display ✅ (Implemented, needs polish)
**Status**: Core working. Layout, widgets, cycling, weather, stocks, news, calendar, now playing all functional.

**Requirements**:
- Two-column BMP dashboard: left = status info, right = cycling widget
- Left column: large time (48px), date + weather icon + temp + battery on one line, calendar event, now playing
- Right column: widget title + separator + content (Health, Stocks, News, Notes)
- Weather icons drawn as Canvas shapes (sun, cloud, rain, snow, storm) — monochrome compatible
- Auto-cycle widgets every 15s (30s for News)
- TouchBar: right tap = next widget, left tap = prev widget (or next news item in News), double tap = dismiss
- Head-up = show/refresh dashboard, head-down = dismiss dashboard
- Notifications interrupt dashboard for 10s then auto-restore
- Settings UI: toggle widgets on/off, configure stock tickers, weather city, auto-cycle toggle

**Open issues**:
- "release to finish recording" firmware text bleeds through on one eye occasionally
- Depth scaling looks like resizing not true depth — needs research on better perception simulation
- Mirror feature on phone app still may not reflect our custom BMP accurately
- Calendar text may still clip at bottom depending on height setting

### Phase 1.5: Enhanced Notifications ✅ (Implemented, needs polish)
**Status**: Working. Hebrew+English, app name header, auto-dismiss, pagination.

**Requirements**:
- Mirror ALL notifications as BMP (Hebrew detected → always BMP, option for Latin too)
- Show app name at top of notification (e.g., "WhatsApp", "Instagram")
- App icon next to app name (NOT implemented yet — need to figure out monochrome icon extraction)
- Multi-page notifications with page indicators
- Unread count badge
- Auto-dismiss after 10 seconds
- Show notifications in BOTH head-up and head-down positions
- TouchBar: right = next notification/page, left = previous, double tap = dismiss

**Open issues**:
- App icons not yet displayed (complex: need to extract, threshold to 1-bit)
- Notification grouping from WhatsApp groups could be better
- Need to verify notification mirroring works reliably after recent changes

### Phase 2: AI Assistant (Partially implemented)
**Status**: Framework exists. AIChatManager, GeminiClient, GroqClient built. Voice input via Sherpa-ONNX ASR.

**Requirements**:
- User activates via touchbar long-press or app button
- Voice → ASR → LLM → BMP response on glasses
- LLM options: Google Gemini 2.5 Flash (free tier), Groq Llama 3.3 (free tier)
- Zero-cost API usage required
- Display "Listening..." while recording, "Thinking..." while waiting for LLM
- Response rendered as paginated BMP with Hebrew support
- Conversation history maintained per session

**Open issues**:
- Sherpa-ONNX model download/management needs UX
- 0xF5 0x17 (firmware AI trigger) conflicts with our AI — may need to intercept or coexist
- Response display needs proper pagination for long answers

### Phase 3: Navigation (Backend exists, UI is BROKEN)
**Status**: NavigationManager, NavigationRenderer, MapRenderer exist in Kotlin. **The entire phone UI screen is non-functional** — buttons are dead, no map shows, user cannot start navigation.

**Native side** (works):
- `NavigationManager.kt` — manages navigation lifecycle, receives GPS updates
- `NavigationRenderer.kt` — renders turn-by-turn instructions as BMP for glasses
- `MapRenderer.kt` — draws road maps as BMP for glasses  
- `NavigationParser.kt` — parses navigation instructions

**Phone UI** (BROKEN — `src/app/miniapps/settings/navigation-config.tsx`):
- "Start" button has **no `onPress` handler** (line ~175-188) — tapping does nothing
- "Your location" / "Choose destination" are **static text** (line ~71-97) — no input, no search, no picker
- Travel mode buttons (Walking/Cycling) update **local useState only** (line ~129-172) — never sent to native
- Map preview shows **placeholder text** "Start navigation to see map here" (line ~101-126) — no live map
- Google Maps / Waze rows are **labels only** (line ~209-225) — no app launch intent

**Requirements (what SHOULD work)**:
- Destination input: TextInput to type address, or paste Google Maps / Waze share URL
- Address geocoding: Free Nominatim (OpenStreetMap) API or parse lat/lon from URL
- Start button: calls `CoreModule.activateNavigation()` with destination params
- Travel mode: calls `CoreModule.setNavigationMode(mode)` to tell native side
- Map preview: receives BMP from native via `CoreModule.getNavigationMapPreview()` and displays it
- Waze/Google Maps buttons: launch respective app via `Linking.openURL()` intent
- Turn-by-turn directions displayed as BMP on glasses
- Small map sketch on normal view, larger overview on head-up gesture
- Arrow icons for turn directions (drawn as Canvas shapes)
- Online-first, zero-cost (Overpass API for map data)

### Phase 4: Teleprompter, QuickNote, Translate (Backend exists, UI is BROKEN)
**Status**: Native managers exist. **All 3 phone UI tiles are broken** — they route to `local.tsx` WebView which requires LMA HTML bundles that are NOT included in the app. Result: blank/fallback screen.

**Root cause**: Home screen tiles navigate to `/applet/local` with package names (`com.mentra.translate`, `com.mentra.notes`, `com.mentra.teleprompter`). `local.tsx` tries to load HTML from `Documents/lmas/{packageName}/*/index.html`. These files don't exist → fallback message.

**Native side** (works):
- `TeleprompterManager.kt` — sends scrolling text as BMP, handles speed/page control
- `QuickNoteManager.kt` — stores notes, displays them on glasses as BMP
- `TranslateHebrewBridge.kt` — translation logic exists

**Phone UI** (MUST BE REBUILT as proper React Native screens):

**Translate** — create `src/app/miniapps/settings/translate-screen.tsx`:
- Source language picker (auto-detect, English, Hebrew)
- Target language picker (English, Hebrew, Arabic, Russian)
- TextInput for source text
- "Translate" button → call free translation API (LibreTranslate)
- Result display area
- "Send to Glasses" button → `CoreModule.displayTranslation(source, translated, srcLang, tgtLang)`

**QuickNote** — create `src/app/miniapps/settings/quicknote-screen.tsx`:
- TextInput for new note
- Save button → `CoreModule.addQuickNote(text)`
- Display on glasses button → `CoreModule.displayNotesOnGlasses()`
- Scrollable list of saved notes from `CoreModule.getQuickNotes()`
- Delete/clear functionality

**Teleprompter** — create `src/app/miniapps/settings/teleprompter-screen.tsx`:
- Large TextInput / paste area for script text
- Speed slider (WPM)
- Auto-scroll toggle
- Start/Stop buttons → `CoreModule.startTeleprompter(text, autoScroll, speed)` / `CoreModule.stopTeleprompter()`
- Next/Previous page buttons

**Also broken**: Transcribe tile → same local.tsx issue → create `src/app/miniapps/settings/transcribe-screen.tsx`

**All must support Hebrew**.

### Phase 5: App UI & Glasses Mirror (Partially done, many dead buttons)
**Status**: Home screen customized, settings pages exist but MANY have dead/broken UI elements.

**Requirements**:
- Phone app UI similar to Even app style (dark theme, accent colors)
- Home screen: G1 status card (battery, connection, distance indicator), feature tiles
- Glasses Mirror: shows exactly what the glasses display (receives BMP via native events)
- Dashboard settings: widget toggles with inline sub-settings, weather city, stock tickers
- Distance indicator on home screen reads from depth setting dynamically

**Dead buttons / non-functional UI that MUST be fixed**:
1. **AI "Hey Even" toggle** (`ai-config.tsx` ~line 147-161) — `useState` only, no `CoreModule` call
2. **AI Reading speed** (`ai-config.tsx` ~line 163-188) — static `useState(200)`, no slider, no interaction
3. **Home notification badge** (`home.tsx` ~line 188-195) — hardcoded "2", not real unread count
4. **Device info "Unpair"** (`device-info.tsx` ~line 79-90) — calls `disconnect()` not `forget()`
5. **Device info version chevrons** (`device-info.tsx` ~line 70-73) — shows arrow on non-tappable rows
6. **Voice control** (`voice-control.tsx`) — unused state, unused import, inert "Learn More"
7. **Layout settings** (`layout.tsx`) — dummy masonry items, `console.log` drag handler
8. **Dashboard settings** (`dashboard.tsx`) — toggles use `useSetting` only, may not reach native
9. **Brightness drag** (`glasses.tsx` ~line 117-125) — `onBrightnessChange` is `() => {}`
10. **Silent mode** (`home.tsx` ~line 301-305) — optional chaining `?.()` may silently fail
11. **Notification settings** (`notifications.tsx`) — `TODO: fix this`, stale blocklist after toggle
12. **Test mini-app** (`test/mini-app.tsx`) — loads nothing, blank screen
13. **Package loading** (`package/[packageName].tsx`) — commented out content, no spinner

**Open issues**:
- Mirror may show stale/wrong content
- Some settings pages reference removed features
- UI polish pass needed across all screens

### Phase 6: Samsung Health Integration ✅ (Implemented)
**Status**: HealthProvider reads from Android Health Connect (which Samsung Health syncs to).

**Requirements**:
- Display daily steps and calories burned on Health widget
- 5-minute cache to avoid excessive API calls
- Graceful handling when Health Connect not installed or permissions not granted
- Future: real-time workout data (steps, pace, heart rate during runs/walks)

**Open issues**:
- Health Connect permission request flow not implemented in app UI (user must grant manually in Android settings)
- Real-time workout tracking not yet built

## Non-Functional Requirements

- **Zero-cost APIs only** — no paid services. All APIs must have free tiers or be completely free.
- **Battery efficient** — dashboard refresh every 30s, not more. Weather/stocks cached for 5+ minutes.
- **Hebrew-first** — all text rendering must handle RTL/BiDi correctly.
- **Offline resilient** — show cached data when network unavailable.
- **BLE reliable** — handle reconnection, don't flood the BLE pipe, use isSending guards.
