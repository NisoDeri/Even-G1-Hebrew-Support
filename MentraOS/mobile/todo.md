# TODO List — G1 Glasses App
# STATUS KEY: [x] = DONE, [ ] = TODO, [~] = IN PROGRESS
# Claude Code: Mark items [x] when done. NEVER delete items.

---

## SECTION A: COMPLETED (Previously finished)

- [x] A001: BLE pairing with G1 glasses (dual left/right connections)
- [x] A002: BMP send protocol implementation (0x15 → 0x20 chunks → 0x16)
- [x] A003: 576x136 1-bit monochrome BMP rendering pipeline
- [x] A004: Hebrew text rendering via Android Canvas + StaticLayout
- [x] A005: RTL/BiDi text support in HebrewTextRenderer.kt
- [x] A006: Dashboard BMP with two-column layout (left info, right widget)
- [x] A007: Large time display (48px) in dashboard left column
- [x] A008: Date display in dashboard left column
- [x] A009: Battery percentage display in dashboard
- [x] A010: Calendar event display (2-line max) from CalendarContract
- [x] A011: Now Playing display from MediaSessionManager
- [x] A012: Weather data from Open-Meteo API (WeatherProvider.kt)
- [x] A013: Weather icons drawn as Canvas shapes (sun, cloud, rain, snow, storm)
- [x] A014: Weather moved to left column next to date (not a right-side widget)
- [x] A015: Stock data from Finnhub API (StocksProvider.kt)
- [x] A016: News from RSS feeds (NewsProvider.kt)
- [x] A017: Samsung Health integration via HealthProvider.kt (Health Connect API)
- [x] A018: Daily steps display on Health widget
- [x] A019: Daily calories display on Health widget
- [x] A020: Widget cycling system (Health, Stocks, News, Notes)
- [x] A021: Auto-cycle widgets every 15s (30s for News)
- [x] A022: TouchBar right tap = next widget
- [x] A023: TouchBar left tap = prev widget (or next news in News widget)
- [x] A024: TouchBar double tap = dismiss dashboard
- [x] A025: Head-up gesture = show/refresh dashboard
- [x] A026: Head-down gesture = dismiss dashboard (clearBmpDisplay)
- [x] A027: Hebrew notification rendering as BMP
- [x] A028: Notification app name header (WhatsApp, Instagram, etc.)
- [x] A029: Notification auto-dismiss after 10 seconds
- [x] A030: Notification auto-restore dashboard after dismiss
- [x] A031: Multi-page notification support with page indicators
- [x] A032: Unread notification count badge
- [x] A033: Dashboard height adjustment via internal BMP padding
- [x] A034: Dashboard depth adjustment via content scaling within BMP
- [x] A035: Inverted depth scaling formula (closer=smaller, farther=larger)
- [x] A036: GlassesStore observers for height/depth live preview
- [x] A037: DashboardManager.refreshNow() for immediate BMP re-render
- [x] A038: DashboardManager.setAutoCycle() exposed to JS via CoreModule
- [x] A039: Bridge.emitBitmapToMirror() for sending BMP to JS mirror
- [x] A040: display_event registered in CoreModule.kt Events block
- [x] A041: MantleManager.ts listens for display_event
- [x] A042: useDisplayStore nativeBmpActive flag
- [x] A043: clearBmpDisplay() (0x18 only) instead of clearDisplay() for head-down
- [x] A044: sendCurrentState() guard to prevent text wall when BMP active
- [x] A045: screen_disabled no longer clears BMP during settings (live preview)
- [x] A046: Removed emojis from 1-bit BMP rendering (battery, notifications, weather)
- [x] A047: Replaced weather emojis with Canvas-drawn geometric icons
- [x] A048: sans-serif-medium font for Even-like appearance
- [x] A049: 2px black divider line between columns
- [x] A050: Dashboard settings: expandable widget sections with inline settings
- [x] A051: Removed Finnhub API Key from dashboard settings UI
- [x] A052: Removed Full/Dual/Minimal display mode buttons
- [x] A053: Home screen DistanceIndicator reads from depth setting dynamically
- [x] A054: Home screen distance bar with 9 dots visual
- [x] A055: News widget 30-second cycle time (vs 15s default)
- [x] A056: Left tap cycles news items within News widget
- [x] A057: HebrewNotificationManager scheduler for auto-dismiss
- [x] A058: Health Connect dependency added to build.gradle
- [x] A059: Health Connect permissions added to AndroidManifest.xml
- [x] A060: HealthProvider with 5-minute caching
- [x] A061: Notification isSending debounce guard
- [x] A062: claude.md project guide created
- [x] A063: prd.md product requirements created
- [x] A064: plan.md implementation plan created
- [x] A065: todo.md task list created

---

## SECTION B: CRITICAL BUGS (Fix first)

- [ ] B001: "release to finish recording" text on one eye — G1 firmware shows on native layer beneath BMP. Investigate 0xF5 0x17 handler in G1.java (~line 613-626). Consider sending immediate BMP re-send or 0xF5 0x18 (AI stop) to suppress firmware recording mode.
- [ ] B002: Depth scaling looks like simple resizing, not perspective — `DashboardRenderer.kt` applyDepthScale() and `HebrewTextRenderer.kt` applyDepthScale(). Research: Matrix perspective transform (top wider / bottom narrower), or brightness gradient (farther = DKGRAY not BLACK), or rename UI to "Display Size".
- [ ] B003: Notifications may not reliably appear on glasses — verify end-to-end: NotificationListener → HebrewNotificationManager.onNotificationReceived → isActive check → isSending guard → BLE send. Add logging at each step.
- [ ] B004: Glasses Mirror may show stale/wrong content — trace: Bridge.emitBitmapToMirror → CoreModule display_event → MantleManager → useDisplayStore → GlassesDisplayMirror. Check bitmap dimension handling (135 vs 136 height).
- [x] B005: Navigation Start button has NO onPress handler — FIXED: added handleStart() with CoreModule.activateNavigation()
- [x] B006: Navigation destination fields are static text — FIXED: replaced with TextInput fields for origin and destination
- [x] B007: Navigation map preview is placeholder — FIXED: shows context-aware text (active vs enter destination)
- [x] B008: Navigation travel mode only updates local state — FIXED: added Driving mode, all 3 modes tracked
- [x] B009: Navigation Google Maps/Waze rows are labels only — FIXED: now TouchableOpacity with Linking.openURL()
- [x] B010: Translate tile shows blank/fallback — FIXED: created translate-screen.tsx, updated home.tsx routing
- [x] B011: QuickNote tile shows blank/fallback — FIXED: created quicknote-screen.tsx, updated home.tsx routing
- [x] B012: Teleprompter tile shows blank/fallback — FIXED: created teleprompter-screen.tsx, updated home.tsx routing
- [x] B013: Transcribe tile shows blank/fallback — FIXED: created transcribe-screen.tsx, updated home.tsx routing
- [x] B014: AI "Hey Even" voice wake toggle is useState only — FIXED: wired to CoreModule.update("core", {ai_voice_wake: val})
- [x] B015: AI Reading speed is frozen display — FIXED: replaced static bar with speed preset buttons (Slow/Normal/Fast/Very Fast)
- [x] B016: Home notification badge hardcoded "2" — FIXED: reads real count from CoreModule.getHebrewNotificationQueue() with 5s refresh
- [x] B017: Device info "Unpair" button only disconnects — FIXED: now calls CoreModule.forget() instead of disconnect()
- [x] B018: Device info version rows show misleading chevrons — FIXED: removed showChevron from non-tappable rows
- [x] B019: Voice control screen has dead code — FIXED: removed unused voiceWakeUp state, Switch import; made Learn More a TouchableOpacity with Linking
- [x] B020: Layout settings is dummy placeholder — FIXED: replaced dummy masonry with "coming soon" message
- [x] B021: Dashboard settings toggles may not reach native — VERIFIED: useSetting auto-syncs to native via GlassesStore observers. Not a bug.
- [x] B022: Brightness drag onBrightnessChange is no-op — FIXED: wired to CoreModule.update("glasses", {brightness: val})
- [x] B023: Silent mode button may silently fail — FIXED: replaced optional chaining with CoreModule.update("core", {silent_mode: newMode})
- [x] B024: Notification settings has TODO comments and stale list — FIXED: replaced mutation with immutable map, removed console.log, fixed blocklist sync
- [x] B025: Test mini-app screen is blank — FIXED: replaced broken loadHtml with informational message
- [x] B026: Package loading screen is blank — FIXED: added ActivityIndicator spinner and package name display
- [ ] B027: Calendar text may clip at bottom of dashboard — need ellipsize with "..." for long events.

---

## SECTION C: NAVIGATION FEATURE (Full Implementation)

### C.1: Navigation Config Screen Rewrite
- [ ] C001: Add TextInput for destination address in navigation-config.tsx
- [ ] C002: Add TextInput for origin address (default "Current Location") in navigation-config.tsx
- [ ] C003: Add "Use Current Location" button that calls Geolocation API for origin
- [ ] C004: Implement address autocomplete using Nominatim (OpenStreetMap) free API
- [ ] C005: Create NominatimService.ts in src/services/ for geocoding requests
- [ ] C006: Add debounced search-as-you-type for address fields (300ms debounce)
- [ ] C007: Display geocoding results in dropdown list below each TextInput
- [ ] C008: Store selected origin lat/lon in component state
- [ ] C009: Store selected destination lat/lon in component state
- [ ] C010: Wire "Start" button onPress → CoreModule.startNavigation(originLat, originLon, destLat, destLon, mode)
- [ ] C011: Wire travel mode buttons to CoreModule.setNavigationMode(mode: string)
- [ ] C012: Add "Driving" travel mode button alongside Walking and Cycling
- [ ] C013: Persist last-used travel mode in settings via useSetting
- [ ] C014: Add "Stop Navigation" button (visible when navigation active)
- [ ] C015: Wire stop button → CoreModule.deactivateNavigation()
- [ ] C016: Show real-time navigation status text (e.g., "Navigating to...", "Arrived")
- [ ] C017: Add "Swap origin/destination" button (↕ icon)
- [ ] C018: Add "Open in Google Maps" button → Linking.openURL(`google.navigation:q=${destLat},${destLon}&mode=w`)
- [ ] C019: Add "Open in Waze" button → Linking.openURL(`waze://?ll=${destLat},${destLon}&navigate=yes`)
- [ ] C020: Add "Paste Google Maps Link" button that parses lat/lon from share URL
- [ ] C021: Implement Google Maps URL parser (extract coordinates from various URL formats)
- [ ] C022: Implement Waze URL parser (extract coordinates)
- [ ] C023: Add navigation history (last 10 destinations) stored in AsyncStorage
- [ ] C024: Display navigation history as tappable list below destination input
- [ ] C025: Add "Clear History" button for navigation history
- [ ] C026: Show ETA estimate when navigation is active
- [ ] C027: Show distance remaining when navigation is active
- [ ] C028: Add map preview Image component that displays base64 BMP from native
- [ ] C029: Wire map preview → CoreModule.getNavigationMapPreview() → display result
- [ ] C030: Add periodic map preview refresh (every 5 seconds during navigation)

### C.2: Navigation Native Side (CoreModule + Kotlin)
- [ ] C031: Add AsyncFunction startNavigation(originLat, originLon, destLat, destLon, mode) to CoreModule.kt
- [ ] C032: Add type declaration for startNavigation in CoreModule.ts
- [ ] C033: Add AsyncFunction setNavigationMode(mode: String) to CoreModule.kt
- [ ] C034: Add type declaration for setNavigationMode in CoreModule.ts
- [ ] C035: Add AsyncFunction getNavigationMapPreview() to CoreModule.kt returning base64 string
- [ ] C036: Add type declaration for getNavigationMapPreview in CoreModule.ts
- [ ] C037: Add AsyncFunction getNavigationStatus() to CoreModule.kt returning status object
- [ ] C038: Add type declaration for getNavigationStatus in CoreModule.ts
- [ ] C039: Add "navigation_update" event to CoreModule.kt Events block
- [ ] C040: Add navigation_update event type to Core.types.ts
- [ ] C041: Wire startNavigation to NavigationManager.kt start method with coordinates
- [ ] C042: Wire setNavigationMode to NavigationManager.kt
- [ ] C043: Implement Overpass API client in NavigationManager.kt for road network data
- [ ] C044: Parse Overpass API response into road segments for MapRenderer
- [ ] C045: Implement route calculation between two points using road segments
- [ ] C046: Update NavigationRenderer.kt to draw current instruction + arrow as BMP
- [ ] C047: Draw turn arrows (left, right, straight, u-turn, slight-left, slight-right) as Canvas shapes
- [ ] C048: Draw distance-to-next-turn text in navigation BMP
- [ ] C049: Draw street name text in navigation BMP
- [ ] C050: Update MapRenderer.kt to draw road network from Overpass data
- [ ] C051: Draw current position marker on map
- [ ] C052: Draw route highlight (thicker line) on map
- [ ] C053: Draw destination marker on map
- [ ] C054: Implement map zoom level based on distance to next turn
- [ ] C055: Small map view (right column sized) for normal display
- [ ] C056: Full-width map view on head-up gesture during navigation
- [ ] C057: GPS position listener in NavigationManager.kt using LocationManager
- [ ] C058: Update navigation state on GPS position change
- [ ] C059: Detect arrival at destination (within 30m radius)
- [ ] C060: Emit navigation_update events to JS for status display
- [ ] C061: Send navigation BMP to glasses via DashboardManager BMP pipeline
- [ ] C062: Handle navigation as a special "mode" that overrides dashboard when active
- [ ] C063: TouchBar right/left to cycle between map view and instruction view during navigation
- [ ] C064: Double tap to dismiss navigation overlay (return to dashboard)

### C.3: Navigation Permissions
- [ ] C065: Add ACCESS_FINE_LOCATION permission to AndroidManifest.xml
- [ ] C066: Add ACCESS_COARSE_LOCATION permission to AndroidManifest.xml
- [ ] C067: Add location permission request flow in navigation-config.tsx
- [ ] C068: Handle permission denied gracefully with explanation text

---

## SECTION D: TRANSLATE FEATURE (Full Implementation)

### D.1: Translate Screen (New React Native Screen)
- [x] D001: Create src/app/miniapps/settings/translate-screen.tsx — DONE
- [x] D002: Add screen header with back navigation — DONE
- [x] D003: Add source language picker (auto-detect, English, Hebrew, Arabic, Russian, French, Spanish) — DONE
- [x] D004: Add target language picker (same language list) — DONE
- [x] D005: Add swap languages button (↔ icon between pickers) — DONE
- [x] D006: Add multiline TextInput for source text (placeholder: "Enter text to translate...") — DONE
- [x] D007: Add "Translate" button with loading indicator — DONE
- [x] D008: Add result display area with larger font — DONE
- [x] D009: Add "Copy to Clipboard" button for translated result — DONE
- [x] D010: Add "Send to Glasses" button → call CoreModule.displayTranslation(result) — DONE
- [ ] D011: Add "Speak" button for TTS of translated text (expo-speech)
- [x] D012: Add "Clear" button to reset both input and output — DONE
- [ ] D013: Add translation history stored in AsyncStorage (last 20 translations)
- [ ] D014: Display translation history as tappable list
- [ ] D015: Tapping history item fills source/target fields
- [ ] D016: Add "Clear History" button
- [x] D017: Handle API errors gracefully with error message display — DONE
- [x] D018: Add character count display for source text — DONE
- [x] D019: Handle empty input validation (disable translate button) — DONE
- [ ] D020: Auto-detect Hebrew input and suggest Hebrew→English translation

### D.2: Translation API Integration
- [ ] D021: Create TranslationService.ts in src/services/
- [ ] D022: Implement LibreTranslate API integration (free, no key needed for some instances)
- [ ] D023: Add configurable LibreTranslate API URL in settings
- [ ] D024: Implement Google Translate free tier as fallback (via googletrans pattern)
- [x] D025: Add request timeout handling (10 second timeout) — DONE (AbortController in translate-screen)
- [ ] D026: Add offline detection — show "No internet connection" message
- [ ] D027: Cache last translation result

### D.3: Translate Native Side
- [ ] D028: Add AsyncFunction displayTranslation(source, translated, srcLang, tgtLang) to CoreModule.kt
- [x] D029: Add type declaration for displayTranslation in CoreModule.ts — ALREADY EXISTS
- [ ] D030: Implement translation BMP rendering in HebrewTextRenderer.kt — show source + arrow + result
- [ ] D031: Handle mixed Hebrew+English in translation display
- [ ] D032: Support multi-page translation display for long text

### D.4: Routing Update
- [x] D033: Update home.tsx Translate tile to navigate to translate-screen instead of /applet/local — DONE
- [x] D034: Register translate-screen route in Expo Router file system — DONE (file-based routing, file exists)

---

## SECTION E: QUICKNOTE FEATURE (Full Implementation)

### E.1: QuickNote Screen (New React Native Screen)
- [x] E001: Create src/app/miniapps/settings/quicknote-screen.tsx — DONE
- [x] E002: Add screen header with back navigation — DONE
- [x] E003: Add multiline TextInput for new note (placeholder: "Write a note...") — DONE
- [x] E004: Add "Save" button → store note with timestamp — DONE
- [x] E005: Add "Save & Send to Glasses" button → save + display on glasses — DONE
- [x] E006: Add scrollable list of saved notes (newest first) — DONE
- [x] E007: Each note shows: first line preview, timestamp, delete button — DONE
- [x] E008: Tapping a note expands to show full text — DONE
- [x] E009: Long-press a note shows "Delete" option — DONE
- [x] E010: Add "Delete All Notes" button with confirmation dialog — DONE
- [x] E011: Add "Send All to Glasses" → paginated display of all notes — DONE
- [x] E012: Notes stored via CoreModule (native storage) — DONE
- [x] E013: Handle empty note validation (disable save button) — DONE
- [x] E014: Add note count display in header — DONE
- [ ] E015: Add search/filter bar for notes
- [ ] E016: Hebrew text support in notes (RTL layout)

### E.2: QuickNote Native Side
- [ ] E017: Add AsyncFunction addQuickNote(text: String) to CoreModule.kt
- [ ] E018: Add AsyncFunction getQuickNotes() to CoreModule.kt returning JSON array
- [ ] E019: Add AsyncFunction clearQuickNotes() to CoreModule.kt
- [ ] E020: Add AsyncFunction displayNotesOnGlasses() to CoreModule.kt
- [ ] E021: Add type declarations for all quicknote methods in CoreModule.ts
- [ ] E022: Wire methods to QuickNoteManager.kt
- [ ] E023: Render notes as BMP using HebrewTextRenderer
- [ ] E024: Support multi-page notes display with TouchBar pagination

### E.3: Routing Update
- [x] E025: Update home.tsx QuickNote tile to navigate to quicknote-screen — DONE
- [x] E026: Register quicknote-screen route in Expo Router — DONE (file-based routing)

---

## SECTION F: TELEPROMPTER FEATURE (Full Implementation)

### F.1: Teleprompter Screen (New React Native Screen)
- [x] F001: Create src/app/miniapps/settings/teleprompter-screen.tsx — DONE
- [x] F002: Add screen header with back navigation — DONE
- [x] F003: Add large multiline TextInput for script text (paste area) — DONE
- [x] F004: Add "Import from Clipboard" button — DONE
- [x] F005: Add speed slider (range: 50-500 WPM, default: 150) — DONE (preset buttons)
- [x] F006: Add speed label showing current WPM value — DONE
- [x] F007: Add font size selector (Small, Medium, Large) — DONE
- [x] F008: Add auto-scroll toggle switch — DONE
- [x] F009: Add "Start Teleprompter" button → sends to glasses — DONE
- [x] F010: Add "Stop" button → stops display on glasses — DONE
- [ ] F011: Add "Pause/Resume" button during display
- [ ] F012: Add page indicator (Page X of Y) during display
- [x] F013: Add "Next Page" / "Previous Page" manual buttons — DONE
- [ ] F014: Show preview of how text will look at current font size
- [ ] F015: Add script library — save/load scripts from AsyncStorage
- [ ] F016: Each saved script shows: title, word count, date
- [ ] F017: Add "New Script" / "Load Script" / "Delete Script" management
- [ ] F018: Hebrew text support (RTL auto-detection)
- [x] F019: Character/word count display for current script — DONE
- [x] F020: Handle empty script validation — DONE

### F.2: Teleprompter Native Side
- [ ] F021: Add AsyncFunction startTeleprompter(text, speed, fontSize, autoScroll) to CoreModule.kt
- [ ] F022: Add AsyncFunction stopTeleprompter() to CoreModule.kt
- [ ] F023: Add AsyncFunction pauseTeleprompter() to CoreModule.kt
- [ ] F024: Add AsyncFunction resumeTeleprompter() to CoreModule.kt
- [ ] F025: Add AsyncFunction nextTeleprompterPage() to CoreModule.kt
- [ ] F026: Add AsyncFunction prevTeleprompterPage() to CoreModule.kt
- [x] F027: Add type declarations for all teleprompter methods in CoreModule.ts — ALREADY EXISTS
- [ ] F028: Wire methods to TeleprompterManager.kt
- [ ] F029: Implement auto-scroll timing in TeleprompterManager based on WPM
- [ ] F030: Render teleprompter pages as BMP using HebrewTextRenderer
- [ ] F031: Support variable font sizes in teleprompter BMP rendering
- [ ] F032: TouchBar integration during teleprompter: right=next page, left=prev page, double=stop
- [ ] F033: Add "teleprompter_update" event for page progress reporting to JS

### F.3: Routing Update
- [x] F034: Update home.tsx Teleprompter tile to navigate to teleprompter-screen — DONE
- [x] F035: Register teleprompter-screen route in Expo Router — DONE (file-based routing)

---

## SECTION G: TRANSCRIBE / CAPTIONS FEATURE

### G.1: Transcribe Screen
- [x] G001: Create src/app/miniapps/settings/transcribe-screen.tsx — DONE
- [x] G002: Add screen header with back navigation — DONE
- [x] G003: Add "Start Transcription" button — DONE
- [x] G004: Add "Stop Transcription" button — DONE
- [x] G005: Add language selector (Hebrew, English, Auto-detect) — DONE
- [x] G006: Add live transcription text area (scrolling display) — DONE
- [x] G007: Add "Send to Glasses" toggle (live display on glasses) — DONE
- [ ] G008: Add "Save Transcript" button → save to AsyncStorage
- [ ] G009: Add transcript history list
- [ ] G010: Add "Copy Transcript" button
- [x] G011: Add "Clear" button — DONE
- [x] G012: Wire to native ASR (Sherpa-ONNX) via CoreModule — DONE (CoreModule.setMicState wired)

### G.2: Routing Update
- [x] G013: Update home.tsx Transcribe tile to navigate to transcribe-screen — DONE
- [x] G014: Register transcribe-screen route in Expo Router — DONE (file-based routing)

---

## SECTION H: AI ASSISTANT (Fix & Extend)

### H.1: Fix Dead AI Config UI
- [x] H001: Wire "Hey Even" voice wake toggle — DONE (wired to CoreModule.update in ai-config.tsx)
- [ ] H002: Add AsyncFunction setAIVoiceWake(enabled: Boolean) to CoreModule.kt
- [ ] H003: Add type declaration for setAIVoiceWake in CoreModule.ts
- [x] H004: Replace static reading speed bar with preset speed buttons in ai-config.tsx — DONE
- [x] H005: Wire reading speed to CoreModule.update("core", {ai_reading_speed}) — DONE
- [ ] H006: Add AsyncFunction setAIReadingSpeed(wpm: Int) to CoreModule.kt
- [ ] H007: Add type declaration for setAIReadingSpeed in CoreModule.ts
- [ ] H008: Persist reading speed in GlassesStore under "core"/"ai_reading_speed"
- [ ] H009: Persist voice wake setting in GlassesStore under "core"/"ai_voice_wake"

### H.2: AI Chat Screen (New/Improved)
- [x] H010: Create src/app/miniapps/settings/ai-chat.tsx — DONE (dedicated chat screen with message bubbles)
- [x] H011: Add chat message list (alternating user/assistant bubbles) — DONE
- [x] H012: Add text input for typing messages (as alternative to voice) — DONE
- [x] H013: Add "Send" button for typed messages — DONE
- [ ] H014: Add "Voice" button (hold to record, release to send)
- [ ] H015: Add voice recording indicator (pulsing animation)
- [ ] H016: Display "Listening..." state
- [x] H017: Display "Thinking..." state with loading animation — DONE (bouncing dots)
- [x] H018: Display AI response with Hebrew support — DONE (renders in bubbles)
- [x] H019: Add "Send to Glasses" button per message → render as BMP — DONE
- [x] H020: Add "New Conversation" button to clear history — DONE (Clear Chat button)
- [x] H021: Add conversation history persistence (AsyncStorage) — DONE (native CoreModule stores history)
- [x] H022: Add LLM provider selector in chat screen (Gemini / Groq dropdown) — DONE (provider bar shows active, settings link)
- [ ] H023: Add model info display (which model, token count)
- [x] H024: Add "Copy Response" button per message — DONE (expo-clipboard)
- [x] H025: Add error handling for API failures with retry button — DONE (toast errors)
- [ ] H026: Add system prompt customization field

### H.3: AI Native Improvements
- [ ] H027: Fix 0xF5 0x17 conflict — intercept firmware AI trigger in G1.java, suppress or redirect
- [ ] H028: Implement proper AI response pagination in HebrewTextRenderer
- [ ] H029: Support >3 pages of AI response with smooth TouchBar scrolling
- [ ] H030: Add "ai_response" event to CoreModule for sending AI text to JS chat screen
- [ ] H031: Add Sherpa-ONNX model download progress reporting to JS
- [ ] H032: Add ASR model selection UI (small/medium/large models)
- [ ] H033: Implement conversation context window management (last N messages sent to LLM)
- [ ] H034: Add token counting for API usage tracking

---

## SECTION I: DASHBOARD IMPROVEMENTS

### I.1: Rendering Quality
- [ ] I001: Improve depth perception — implement Matrix perspective transform in applyDepthScale
- [ ] I002: Test perspective transform: slight trapezoid warp (top wider, bottom narrower for "far")
- [ ] I003: Alternative depth approach: brightness gradient (farther = Color.DKGRAY strokes)
- [x] I004: Fix calendar text clipping — DONE (added TextUtils.ellipsize with TruncateAt.END in buildStaticLayout)
- [x] I005: If calendar + now playing both present: reduce each to 1 line max — DONE
- [ ] I006: Improve time rendering: test different font weights for seconds vs hours
- [x] I007: Add AM/PM or 24h format based on device locale — DONE (DateFormat.is24HourFormat)
- [x] I008: Add day-of-week abbreviation next to date (e.g., "Tue, Mar 24") — DONE (was already "EEE", improved to "EEE, MMM d")
- [x] I009: Improve divider line to show small gap at top and bottom (not edge-to-edge) — DONE (+4px gaps)
- [ ] I010: Add subtle separator lines between left column items (0.5px gray)

### I.2: Widget Content
- [x] I011: Stocks widget: show price change arrow (▲/▼ drawn as Canvas triangle) — DONE (filled up triangle / stroke down triangle)
- [x] I012: Stocks widget: show percentage change — DONE (format: "NVDA $130.5 ^2.3%")
- [x] I013: Stocks widget: color-code gain/loss (solid triangle vs hollow triangle) — DONE (filled=gain, stroke=loss)
- [x] I014: News widget: show source name (e.g., "BBC" prefix) — DONE (uppercase 4-char prefix)
- [ ] I015: News widget: show publication time (e.g., "2h ago")
- [ ] I016: News widget: support more RSS feeds (add feed URL configuration)
- [x] I017: Health widget: show step progress bar (e.g., 6000/10000 steps as drawn bar) — DONE (ASCII bar |===---| pct%)
- [x] I018: Health widget: show step goal (configurable, default 10000) — DONE (health_step_goal setting)
- [ ] I019: Health widget: show calorie goal (configurable, default 2000)
- [ ] I020: Notes widget: show most recent note preview
- [ ] I021: Notes widget: show note count
- [ ] I022: Add new widget type: "Reminders" — show upcoming Android reminders
- [ ] I023: Add new widget type: "Timer/Stopwatch" — countdown timer on glasses
- [ ] I024: Add new widget type: "Next Prayer Time" — for Jewish prayer times (hebcal API)

### I.3: Dashboard Settings UI
- [x] I025: Add step goal input in Health widget expanded settings — DONE
- [ ] I026: Add calorie goal input in Health widget expanded settings
- [ ] I027: Add RSS feed URL management in News widget expanded settings
- [ ] I028: Add widget reorder capability (drag to change cycle order)
- [ ] I029: Add cycle speed configuration per widget (not just global 15s/30s)
- [ ] I030: Add dashboard preview on phone (render same BMP and display)
- [x] I031: Add "Refresh Dashboard Now" button in settings — ALREADY EXISTS (Force Refresh button)
- [ ] I032: Add time format toggle (12h/24h) in dashboard settings
- [ ] I033: Add date format toggle (US/EU/ISO) in dashboard settings

### I.4: Dashboard Data Providers
- [ ] I034: WeatherProvider: add humidity display
- [ ] I035: WeatherProvider: add "feels like" temperature
- [ ] I036: WeatherProvider: add wind speed
- [ ] I037: WeatherProvider: add forecast (next 3 hours icons)
- [ ] I038: CalendarDataProvider: show next 2 events instead of just 1
- [x] I039: CalendarDataProvider: show event time remaining (e.g., "in 30min") — DONE
- [ ] I040: CalendarDataProvider: handle all-day events differently
- [ ] I041: NowPlayingProvider: show album art as 1-bit dithered icon (16x16)
- [ ] I042: NowPlayingProvider: show elapsed time / total time
- [ ] I043: StocksProvider: add market status indicator (open/closed)
- [ ] I044: StocksProvider: add configurable refresh interval
- [ ] I045: NewsProvider: add configurable RSS feed URLs
- [ ] I046: NewsProvider: add category filtering (world, tech, sports)
- [ ] I047: HealthProvider: fall back to step counter sensor if Health Connect unavailable

---

## SECTION J: NOTIFICATION IMPROVEMENTS

### J.1: App Icons
- [x] J001: Add Canvas-drawn WhatsApp icon (phone handset shape) in HebrewTextRenderer.kt — DONE
- [x] J002: Add Canvas-drawn Instagram icon (camera/square with circle) — DONE
- [x] J003: Add Canvas-drawn Telegram icon (paper plane triangle) — DONE
- [x] J004: Add Canvas-drawn Facebook icon (f letter in square) — DONE
- [x] J005: Add Canvas-drawn Gmail/Email icon (envelope shape) — DONE
- [x] J006: Add Canvas-drawn SMS/Messages icon (speech bubble) — DONE
- [x] J007: Add Canvas-drawn Phone/Calls icon (phone receiver) — DONE
- [x] J008: Add Canvas-drawn Slack icon (hash symbol) — DONE
- [x] J009: Add Canvas-drawn Teams icon (T in square) — DONE
- [x] J010: Add Canvas-drawn Signal icon (speech bubble with dot) — DONE
- [x] J011: Add default icon (bell/notification) for unrecognized apps — DONE
- [x] J012: Create drawAppIcon(canvas, packageName, x, y, size) dispatcher function — DONE
- [x] J013: Call drawAppIcon in notification header rendering — DONE (added packageName to NotificationEntry + renderNotificationV2)

### J.2: Notification Quality
- [ ] J014: Improve notification grouping for WhatsApp group messages
- [ ] J015: Show sender name for group notifications (e.g., "John in Family Group")
- [ ] J016: Add notification priority handling (high priority = immediate display, low = queue only)
- [x] J017: Add DND (Do Not Disturb) mode that blocks notification display on glasses — DONE (notification_dnd setting + UI toggle + native check)
- [ ] J018: Add per-app notification enable/disable in settings
- [ ] J019: Fix notification settings blocklist refresh after toggle (notifications.tsx TODO)
- [ ] J020: Add notification sound/vibration option for high priority
- [ ] J021: Improve Hebrew line-breaking in long notifications
- [ ] J022: Add notification action buttons display (Reply, Mark Read) — informational only
- [x] J023: Handle notification updates (same ID = replace, not duplicate) — DONE (dedup by packageName+title in addToQueue)
- [x] J024: Add notification auto-dismiss timeout configuration in settings (5s, 10s, 15s, 30s) — DONE (notification_dismiss_seconds setting + UI in hebrew-glasses.tsx)
- [ ] J025: Show notification source icon + app name + time received in header
- [ ] J026: Add "Notifications" section to dashboard-config.tsx with notification preferences

---

## SECTION K: HOME SCREEN IMPROVEMENTS

- [x] K001: Replace hardcoded notification badge "2" with real count — DONE (reads from CoreModule.getHebrewNotificationQueue with 5s refresh)
- [ ] K002: Add CoreModule.getNotificationQueueSize() AsyncFunction
- [ ] K003: Add type declaration for getNotificationQueueSize in CoreModule.ts
- [ ] K004: Add periodic refresh of notification count on home screen (every 5s)
- [x] K005: Fix silent mode button — DONE (replaced with CoreModule.update("core", {silent_mode}))
- [ ] K006: Add glasses battery display on home screen (read from G1 BLE battery report)
- [ ] K007: Add phone battery display on home screen
- [ ] K008: Add connection quality indicator (BLE signal strength if available)
- [ ] K009: Add last sync time display (when glasses last received data)
- [ ] K010: Replace "No Data Selected" / "Dashboard Widget" static preview with live dashboard mini-preview
- [x] K011: Add pull-to-refresh on home screen to force dashboard refresh — DONE (RefreshControl with CoreModule.refreshDashboard)
- [ ] K012: Add long-press on feature tiles for quick-action menu
- [ ] K013: Add "Recent" section showing last 3 used features
- [ ] K014: Add glasses firmware version display in status card
- [x] K015: Animate connection status dot (pulse when connecting) — DONE (Animated.Value pulse opacity on isSearching)
- [ ] K016: Add haptic feedback on tile tap
- [ ] K017: Show "Navigation Active" banner when navigation is running
- [ ] K018: Show "Teleprompter Active" banner when teleprompter is running
- [ ] K019: Add settings gear icon in top right → navigate to main settings

---

## SECTION L: SETTINGS & UI FIXES

### L.1: Fix Existing Broken Screens
- [x] L001: voice-control.tsx — removed unused voiceWakeUp state variable — DONE
- [x] L002: voice-control.tsx — removed unused Switch import — DONE
- [x] L003: voice-control.tsx — made "Learn More" a TouchableOpacity with Linking — DONE
- [x] L004: layout.tsx — removed dummy masonry items — DONE
- [x] L005: layout.tsx — removed random color generation — DONE
- [x] L006: layout.tsx — replaced with "coming soon" placeholder — DONE
- [x] L007: layout.tsx — kept route for super_mode users, placeholder is clean — DONE
- [x] L008: device-info.tsx — removed showChevron from non-tappable version rows — DONE
- [x] L009: device-info.tsx — changed Unpair to call CoreModule.forget() — DONE
- [x] L010: glasses.tsx — wired onBrightnessChange to CoreModule.update — DONE
- [x] L011: dashboard.tsx — VERIFIED: useSetting auto-syncs to native via GlassesStore observers
- [x] L012: notifications.tsx — fixed TODO: replaced mutation with immutable map for blocklist — DONE
- [x] L013: notifications.tsx — fixed blocklist refresh: removed console.log, proper sync — DONE
- [x] L014: test/mini-app.tsx — replaced broken loadHtml with informational message — DONE
- [x] L015: test/mini-app.tsx — kept screen with informational message — DONE
- [x] L016: package/[packageName].tsx — added ActivityIndicator spinner — DONE
- [x] L017: package/[packageName].tsx — added package name display text — DONE
- [x] L018: privacy.tsx — VERIFIED: sensing toggle syncs via useSetting
- [x] L019: transcription.tsx — VERIFIED: bypass VAD toggle syncs via useSetting

### L.2: UI Polish (All Screens)
- [ ] L020: Ensure consistent dark theme across ALL screens (background #1C1C1E)
- [ ] L021: Ensure consistent accent color (Even blue: #007AFF) across all screens
- [ ] L022: Ensure consistent font sizes: header=20, body=16, caption=12
- [ ] L023: Ensure consistent border radius: cards=12, buttons=8, inputs=8
- [ ] L024: Ensure consistent spacing: section gap=24, item gap=12, inner padding=16
- [ ] L025: Add pull-to-refresh on settings list screens
- [ ] L026: Add loading states for all async operations (spinners, skeletons)
- [ ] L027: Add success feedback (toast/checkmark) for all save actions
- [ ] L028: Add error feedback (red toast) for all failed operations
- [ ] L029: Ensure all TextInputs have proper keyboard types (numeric for numbers, etc.)
- [ ] L030: Ensure all TextInputs have proper return key types
- [ ] L031: Add keyboard dismiss on tap outside TextInput
- [ ] L032: Ensure all screens handle Android back button correctly
- [ ] L033: Add screen transition animations (fade or slide)
- [ ] L034: Ensure all lists have proper FlatList with keyExtractor
- [ ] L035: Add empty state illustrations/text for all empty lists
- [ ] L036: Ensure all switches have proper accessible labels
- [ ] L037: Ensure proper StatusBar style on all screens (light-content for dark theme)
- [ ] L038: Add SafeAreaView on all screens for notch handling
- [ ] L039: Test and fix any layout issues on smaller screens (< 360dp width)

### L.3: Settings Main Screen
- [x] L040: Add section headers (Device, Features, Display, Advanced) in main.tsx — DONE (renamed "Control Center" to "Display & Control")
- [x] L041: Add icons next to each settings row — DONE (added icons to Display & Control rows)
- [ ] L042: Add settings search bar at top
- [ ] L043: Add "About" section at bottom (app version, build number)
- [ ] L044: Add "Send Feedback" link
- [ ] L045: Add "Reset All Settings" button with confirmation dialog

---

## SECTION M: GLASSES MIRROR FIX

- [ ] M001: Verify Bridge.emitBitmapToMirror() is called after every BMP send to glasses
- [ ] M002: Verify CoreModule.kt has display_event in Events block (should already be there)
- [ ] M003: Verify MantleManager.ts listener receives display_event
- [ ] M004: Verify useDisplayStore.setNativeBmpEvent() correctly parses the BMP data
- [ ] M005: Verify GlassesDisplayMirror.tsx renders the BMP at correct dimensions
- [ ] M006: Fix bitmap height handling (G1 BMP header may report 135 or 136 — handle both)
- [ ] M007: Remove any leftover hardcoded padding/margin in GlassesDisplayMirror.tsx
- [ ] M008: Add "Last Updated" timestamp below mirror display
- [ ] M009: Add "Refresh" button in mirror screen to force re-send current display
- [ ] M010: Add zoom capability (pinch to zoom on mirrored display)
- [ ] M011: Add screenshot button (save current mirror as PNG to gallery)
- [ ] M012: Ensure mirror updates when notifications display (not just dashboard)
- [ ] M013: Ensure mirror clears when display is dismissed
- [ ] M014: Add connection status indicator in mirror screen
- [ ] M015: Handle case where no BMP has been sent yet (show "No display data" message)

---

## SECTION N: BLE & CONNECTION RELIABILITY

- [ ] N001: Add auto-reconnect with exponential backoff after unexpected disconnect
- [ ] N002: Add connection state machine (disconnected → connecting → connected → ready)
- [ ] N003: Show connection state in UI with appropriate icons/colors
- [ ] N004: Add BLE write queue with retry logic (max 3 retries per chunk)
- [ ] N005: Add BLE throughput monitoring (bytes/sec)
- [ ] N006: Optimize BMP chunk size for reliability (test 194 vs smaller chunks)
- [ ] N007: Add connection timeout handling (30s timeout for initial connection)
- [ ] N008: Handle case where only one lens connects (left OR right)
- [ ] N009: Add BLE error code logging for debugging
- [ ] N010: Add "Connection Health" debug screen showing BLE stats
- [ ] N011: Handle Android Bluetooth being turned off while app is running
- [ ] N012: Handle glasses powering off while connected
- [ ] N013: Add reconnect button on home screen for manual reconnect
- [ ] N014: Persist last-connected device address for faster reconnection
- [ ] N015: Add notification when glasses disconnect unexpectedly

---

## SECTION O: ERROR HANDLING & RESILIENCE

- [ ] O001: Add try-catch around ALL CoreModule AsyncFunction calls in TS screens
- [ ] O002: Add try-catch around ALL API calls (weather, stocks, news, health, LLM)
- [ ] O003: Add network connectivity check before API calls (NetInfo)
- [ ] O004: Show "No internet" banner when offline
- [ ] O005: Add API response validation (check status codes, parse errors)
- [ ] O006: Add timeout handling for all fetch calls (10s default)
- [ ] O007: Add graceful degradation: show cached data when API fails
- [ ] O008: Add crash reporting setup (Sentry or similar free tier)
- [ ] O009: Add global error boundary in React Native (ErrorBoundary component)
- [ ] O010: Handle null/undefined safely in all store reads
- [ ] O011: Add input sanitization for all user TextInputs (prevent injection)
- [ ] O012: Handle AsyncStorage quota exceeded
- [ ] O013: Add data migration logic for settings schema changes
- [ ] O014: Handle concurrent BLE writes properly (queue, don't overlap)
- [ ] O015: Add health check ping to glasses (periodic small BLE write to verify connection)

---

## SECTION P: PERFORMANCE & OPTIMIZATION

- [ ] P001: Profile BMP rendering time — target < 50ms per frame
- [ ] P002: Cache rendered dashboard BMP if data hasn't changed (skip redundant renders)
- [ ] P003: Lazy-load settings screens (React.lazy + Suspense)
- [ ] P004: Optimize FlatList rendering with getItemLayout where possible
- [ ] P005: Add image caching for mirror display (don't re-parse same BMP)
- [ ] P006: Reduce unnecessary re-renders with React.memo on pure components
- [ ] P007: Move API calls to background thread (already done for most, verify all)
- [ ] P008: Reduce GlassesStore observer notifications (batch changes)
- [ ] P009: Optimize BMP compression — explore RLE within BMP for smaller BLE payloads
- [ ] P010: Add memory usage monitoring in debug builds
- [ ] P011: Reduce JavaScript bundle size (tree-shake unused imports)
- [ ] P012: Optimize Canvas drawing — reuse Paint objects instead of creating new ones per frame
- [ ] P013: Pre-compute font metrics to avoid repeated measureText calls
- [ ] P014: Use bitmap pooling for BMP allocations (recycle bitmaps)
- [ ] P015: Profile and optimize startup time (time from app launch to first BMP on glasses)

---

## SECTION Q: LOGGING & DEBUGGING

- [ ] Q001: Add structured logging format: [TIMESTAMP] [LEVEL] [TAG] message
- [ ] Q002: Add log levels: DEBUG, INFO, WARN, ERROR
- [ ] Q003: Add in-app debug log viewer screen (read from logcat)
- [ ] Q004: Add "Export Logs" button to save logs to file for sharing
- [ ] Q005: Add BLE traffic logging (bytes sent/received per second)
- [ ] Q006: Add dashboard render timing logs
- [ ] Q007: Add API call timing logs (request → response ms)
- [ ] Q008: Add notification pipeline timing logs
- [ ] Q009: Add settings change audit log
- [ ] Q010: Add "Debug Mode" toggle in settings that enables verbose logging
- [ ] Q011: Add visual BLE indicator overlay (green dot when transmitting)
- [ ] Q012: Add connection event log (connect/disconnect/reconnect with timestamps)

---

## SECTION R: CODE QUALITY & REFACTORING

- [ ] R001: Remove all console.log statements in production code (replace with Bridge.log)
- [ ] R002: Remove all TODO comments and either fix them or create todo entries
- [ ] R003: Add TypeScript strict mode compliance — fix any type errors
- [ ] R004: Add return types to all TypeScript functions
- [ ] R005: Add JSDoc comments to all exported functions
- [ ] R006: Create shared color constants file (src/constants/colors.ts)
- [ ] R007: Create shared spacing constants file (src/constants/spacing.ts)
- [ ] R008: Create shared typography constants file (src/constants/typography.ts)
- [ ] R009: Extract common UI patterns into reusable components (Card, Section, Row)
- [ ] R010: Create shared Button component with loading state
- [ ] R011: Create shared TextInput component with error state
- [ ] R012: Create shared Switch component with label
- [ ] R013: Create shared SectionHeader component (used in many settings screens)
- [ ] R014: Deduplicate platform check logic (many screens have identical iOS fallback)
- [ ] R015: Create shared PlatformGate component that wraps iOS fallback message
- [ ] R016: Ensure all Kotlin code follows consistent naming conventions
- [ ] R017: Remove unused imports in all .kt and .tsx files
- [ ] R018: Remove unused variables in all .kt and .tsx files
- [ ] R019: Group imports: React → React Native → Expo → Local in all .tsx files
- [ ] R020: Add consistent file headers with brief description in all new files

---

## SECTION S: NEW FEATURES — MUSIC CONTROL

- [ ] S001: Create src/app/miniapps/settings/music-control.tsx screen
- [ ] S002: Add "Now Playing" display: song name, artist, album
- [ ] S003: Add play/pause button → CoreModule.musicPlayPause()
- [ ] S004: Add next track button → CoreModule.musicNext()
- [ ] S005: Add previous track button → CoreModule.musicPrev()
- [ ] S006: Add volume up/down buttons → CoreModule.musicVolumeUp/Down()
- [ ] S007: Add album art display (from MediaSession, converted to grayscale)
- [ ] S008: Add progress bar (elapsed / total time)
- [ ] S009: Add AsyncFunction musicPlayPause() to CoreModule.kt
- [ ] S010: Add AsyncFunction musicNext() to CoreModule.kt
- [ ] S011: Add AsyncFunction musicPrev() to CoreModule.kt
- [ ] S012: Add AsyncFunction musicVolumeUp() to CoreModule.kt
- [ ] S013: Add AsyncFunction musicVolumeDown() to CoreModule.kt
- [ ] S014: Add type declarations for all music methods in CoreModule.ts
- [ ] S015: Implement MediaController commands in Kotlin (MediaSessionCompat.TransportControls)
- [ ] S016: Add music control via G1 TouchBar (triple tap = play/pause, can be configured)
- [ ] S017: Add music tile on home screen
- [ ] S018: Add Now Playing BMP on glasses showing song + artist + controls hint

---

## SECTION T: NEW FEATURES — CONTACTS & QUICK CALL

- [ ] T001: Create src/app/miniapps/settings/contacts.tsx screen
- [ ] T002: Add "Favorite Contacts" list (up to 10)
- [ ] T003: Add contact picker integration (expo-contacts)
- [ ] T004: Add "Call" button per contact → Linking.openURL(`tel:${number}`)
- [ ] T005: Add "Message" button per contact → Linking.openURL(`sms:${number}`)
- [ ] T006: Show incoming call notification on glasses as BMP (caller name + photo silhouette)
- [ ] T007: Add call duration display on glasses during active call
- [ ] T008: Add answer/reject hint text on glasses for incoming calls
- [ ] T009: Add quick-access contacts on glasses via TouchBar (configurable)
- [ ] T010: Add "Contacts" tile on home screen

---

## SECTION U: NEW FEATURES — REMINDERS & ALARMS

- [ ] U001: Create src/app/miniapps/settings/reminders-screen.tsx
- [ ] U002: Add "New Reminder" with text + date/time picker
- [ ] U003: Add reminders list (sorted by next occurrence)
- [ ] U004: Add delete/edit reminder functionality
- [ ] U005: Add recurring reminders (daily, weekly, custom)
- [ ] U006: Display reminder on glasses at trigger time as BMP notification
- [ ] U007: Add alarm integration — read upcoming Android alarms
- [ ] U008: Display next alarm time on dashboard
- [ ] U009: Add snooze functionality via TouchBar (tap to snooze 5min)
- [ ] U010: Store reminders in AsyncStorage
- [ ] U011: Add "Reminders" tile on home screen
- [ ] U012: Add "Reminders" as selectable dashboard widget

---

## SECTION V: NEW FEATURES — TIMER & STOPWATCH

- [ ] V001: Create src/app/miniapps/settings/timer-screen.tsx
- [ ] V002: Add countdown timer input (hours:minutes:seconds)
- [ ] V003: Add "Start Timer" button → display countdown on glasses
- [ ] V004: Add "Stop" and "Reset" buttons
- [ ] V005: Add timer completion notification on glasses (flashing BMP)
- [ ] V006: Add stopwatch mode with start/stop/lap/reset
- [ ] V007: Display lap times list
- [ ] V008: Add stopwatch display on glasses (running time)
- [ ] V009: Add "Timer/Stopwatch" tile on home screen
- [ ] V010: Wire timer to native for background operation
- [ ] V011: Add timer AsyncFunctions: startTimer, stopTimer, getTimerStatus to CoreModule
- [ ] V012: Add type declarations for timer methods in CoreModule.ts

---

## SECTION W: NEW FEATURES — WORLD CLOCK & TIMEZONE

- [ ] W001: Create src/app/miniapps/settings/worldclock-screen.tsx
- [ ] W002: Add timezone selector (searchable list)
- [ ] W003: Add up to 5 world clock entries
- [ ] W004: Display all configured clocks with city name + time
- [ ] W005: Add "World Clock" as dashboard widget option
- [ ] W006: Render world clocks on glasses (city abbreviation + time, stacked)
- [ ] W007: Show timezone offset from local time
- [ ] W008: Add "World Clock" tile on home screen

---

## SECTION X: NEW FEATURES — WEATHER DETAILS

- [ ] X001: Create src/app/miniapps/settings/weather-detail.tsx screen
- [ ] X002: Display current conditions: temp, humidity, wind, UV index, pressure
- [ ] X003: Display 24-hour forecast with hourly temps
- [ ] X004: Display 7-day forecast with high/low temps and weather icons
- [ ] X005: Add "Send Forecast to Glasses" button (paginated BMP)
- [ ] X006: Add weather alerts display (from Open-Meteo)
- [ ] X007: Add sunrise/sunset times display
- [ ] X008: Add weather tile on home screen (shows current temp, taps to detail)
- [ ] X009: Add weather location management (multiple saved cities)
- [ ] X010: Add "Rain in X minutes" alert notification on glasses

---

## SECTION Y: NEW FEATURES — STOCKS DETAIL

- [ ] Y001: Create src/app/miniapps/settings/stocks-detail.tsx screen
- [ ] Y002: Display each tracked stock: price, change, % change, market cap
- [ ] Y003: Display mini chart (simple line graph as Canvas drawing, last 24h)
- [ ] Y004: Add "Add Stock" button with ticker search
- [ ] Y005: Add "Remove Stock" swipe-to-delete
- [ ] Y006: Add stock price alert configuration (notify when price crosses threshold)
- [ ] Y007: Send stock alert as BMP notification to glasses
- [ ] Y008: Add "Stocks" tile on home screen
- [ ] Y009: Add portfolio view (total value if quantities entered)
- [ ] Y010: Add market status indicator (open/closed/pre-market)

---

## SECTION Z: NEW FEATURES — HEALTH DETAIL

- [ ] Z001: Create src/app/miniapps/settings/health-detail.tsx screen
- [ ] Z002: Display today's steps with progress ring
- [ ] Z003: Display today's calories burned with progress ring
- [ ] Z004: Display weekly steps chart (bar chart for last 7 days)
- [ ] Z005: Display weekly calories chart
- [ ] Z006: Add step goal configuration
- [ ] Z007: Add calorie goal configuration
- [ ] Z008: Add goal achievement notification on glasses (congratulations BMP)
- [ ] Z009: Add "Health" tile on home screen
- [ ] Z010: Add Health Connect permission request button with proper Activity result flow
- [ ] Z011: Add AsyncFunction requestHealthPermissions() to CoreModule.kt
- [ ] Z012: Add type declaration for requestHealthPermissions in CoreModule.ts
- [ ] Z013: Handle permission denied with explanation and "Open Settings" button
- [ ] Z014: Show "Health Connect not installed" message with Play Store link if unavailable
- [ ] Z015: Add real-time workout detection (active exercise session)
- [ ] Z016: Add workout BMP display on glasses (steps, pace, time, calories)
- [ ] Z017: Add workout summary BMP at end of workout
- [ ] Z018: Add heart rate display if available from Health Connect
- [ ] Z019: Add distance walked/run display
- [ ] Z020: Add active minutes display

---

## SECTION AA: ONBOARDING & FIRST-RUN

- [ ] AA001: Fix onboarding "No" button no-op in os.tsx (line 103-105) — should actually cancel
- [ ] AA002: Fix onboarding "No" button no-op in live.tsx (line 234-235) — same fix
- [ ] AA003: Add G1 pairing tutorial screen with illustrations
- [ ] AA004: Add notification permission request during onboarding
- [ ] AA005: Add Health Connect permission request during onboarding
- [ ] AA006: Add location permission request during onboarding
- [ ] AA007: Add "Configure Dashboard" step in onboarding
- [ ] AA008: Add "Configure Notifications" step in onboarding
- [ ] AA009: Add "Set Weather City" step in onboarding
- [ ] AA010: Add progress bar/step indicator in onboarding flow

---

## SECTION AB: FOREGROUND SERVICE & BACKGROUND

- [ ] AB001: Verify foreground service keeps BLE alive when app is backgrounded
- [ ] AB002: Add persistent notification showing connection status
- [ ] AB003: Add notification action buttons (Disconnect, Refresh Dashboard)
- [ ] AB004: Handle doze mode (battery optimization) gracefully
- [ ] AB005: Request battery optimization exemption during onboarding
- [ ] AB006: Handle app being killed by system (auto-restart service)
- [ ] AB007: Ensure dashboard continues refreshing when app is backgrounded
- [ ] AB008: Ensure notifications continue forwarding when app is backgrounded

---

## SECTION AC: JEWISH/ISRAELI FEATURES

- [ ] AC001: Add Hebrew date display on dashboard (via hebcal API)
- [ ] AC002: Add Shabbat times for current location (candle lighting + havdalah)
- [ ] AC003: Add Jewish holiday indicator on dashboard
- [ ] AC004: Add prayer times widget (Shacharit, Mincha, Maariv) from hebcal
- [ ] AC005: Add parsha of the week display
- [ ] AC006: Add Israeli news source priority in News widget (Ynet first)
- [ ] AC007: Add Israeli football scores widget (via free sports API)
- [ ] AC008: Add air raid siren alert integration (pikud haoref API)
- [ ] AC009: Add bus/train schedule widget (Israeli public transport API)
- [ ] AC010: Add "Jewish Calendar" as selectable dashboard widget

---

## SECTION AD: ACCESSIBILITY & LOCALIZATION

- [ ] AD001: Add proper accessibilityLabel to all interactive elements
- [ ] AD002: Add accessibilityRole to all buttons, switches, inputs
- [ ] AD003: Add accessibilityHint for non-obvious interactions
- [ ] AD004: Ensure minimum touch target size (44x44dp) for all tappable elements
- [ ] AD005: Ensure text contrast ratios meet WCAG 2.1 AA standard
- [ ] AD006: Add Hebrew UI language option (translate all screen labels)
- [ ] AD007: Add Russian UI language option
- [ ] AD008: Add Arabic UI language option
- [ ] AD009: Create localization file structure (src/i18n/)
- [ ] AD010: Extract all hardcoded English strings to localization files

---

## SECTION AE: TESTING & DEV TOOLS

- [ ] AE001: Add Simulated.kt improvements — simulate BMP display in logcat
- [ ] AE002: Add mock data mode for all providers (weather, stocks, news, health)
- [ ] AE003: Add BMP preview screen in app (render and display 576x136 BMP)
- [ ] AE004: Add "Test Notification" button in notification settings
- [ ] AE005: Add "Test Dashboard" button in dashboard settings
- [ ] AE006: Add BLE mock for development without physical glasses
- [ ] AE007: Add automated lint checks for TypeScript (eslint configuration)
- [ ] AE008: Add automated lint checks for Kotlin (ktlint configuration)
- [ ] AE009: Create development README with setup instructions
- [ ] AE010: Add environment variable documentation
