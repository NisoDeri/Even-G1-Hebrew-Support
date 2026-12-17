# Status: 2026-12-17

Work done on a fresh Windows PC, following the code review
("Even G1 Hebrew Support — code review & roadmap", the PDF outside the repo).
The review's phases 0–2 (instrumentation, BLE transport, display arbiter) are written, plus
navigation step 1, Hebrew rendering quality and some UI fixes.

> **Nothing here has been compiled or run yet.** The first Gradle build was still in its
> configuration and dependency-download stage when this was committed. Treat this commit as
> unverified code. See "What was tested".

---

## 1. What changed

### Phase 0: instrumentation
- `sgcs/g1/G1Debug.kt` (new):
  - per-side TX/RX hex ring buffer, plus logcat output (tag `G1RAW`) behind the `g1_raw_log` setting;
  - BMP ok/failed/recovery counters, write retry/failure counters and flash writes per hour;
  - the last `0xF5` events and the last `0x39` reply per lens.
- New debug screen `src/app/miniapps/settings/g1-debug.tsx`, linked from Developer Settings → "G1 Debug":
  - shows the display owner and frame counters, BMP stats, navigation status, F5 events and the packet log;
  - sends raw hex to L, R or both and shows the replies; presets: `18`, `2C 01`, `39 04 00 00`, `6E 74`;
  - toggles: raw log, navigation samples, depth-disparity experiment.
- Navigation sample recorder (setting `nav_sample_log`): every Maps/Waze notification (all extras +
  the large icon as PNG) goes to `Android/data/com.mentra.mentra/files/nav_samples/`.
  Pull with `adb pull /sdcard/Android/data/com.mentra.mentra/files/nav_samples`.
- New native functions: `getG1Debug`, `clearG1Debug`, `sendG1RawCommand`, `getNavigationStatus`,
  `getTeleprompterStatus`, `deleteQuickNote`, `previewDashboard`. New events: `navigation_update`,
  `teleprompter_status`. TypeScript types added in `modules/core/src`.

### Phase 1: BLE transport (review bugs 1–3)
`sgcs/g1/G1Transport.kt` (new) replaces the old send queue, worker thread and BMP thread pool in `G1.java`:
- **One writer thread per lens.** Every write, including no-response BMP chunks, waits for
  `onCharacteristicWrite`. A refused (busy) write is retried with backoff instead of being dropped.
  Uses the API 33 `writeCharacteristic(char, value, type)` where available.
- **Reply correlator**, keyed by side + command byte. `request()` / `requestBoth()` return the
  glasses' actual reply.
- **BMP send:** chunks → `20 0D 0E` (must reply `20 C9`) → `16 <crc>` (byte 5 must be `C9`), on
  both lenses. It counts as success only when both lenses acked.
- **Recovery:** after any failure it sends `20 0D 0E` + `16 00 00 00 00`, waits 100 ms and retries
  once. The same reset runs before the first BMP after each connect.
- `G1.java`: notifications are copied in the GATT callback. Before, `getValue()` was read later on
  the main thread and could already hold the next packet. The callback's side is used instead of
  `device.getName()`, which can be null. `displayBitmapImage()` now returns `boolean`, refuses to
  block the main thread, and has a per-eye variant. About 770 lines of dead BMP code were removed.
- `clearDisplay()` sends only `0x18`. The old blank `0x4E` text opened the Even AI screen (bug 6).
  `showHomeScreen()` sends `0x18` instead of blank text.

### Phase 2: DisplayArbiter (review bugs 4, 5, 9, 11)
`display/DisplayArbiter.kt` (new) is the only path to the display.
- **Owners by priority:** NOTIFICATION > SYSTEM > NAVIGATION > AI = TELEPROMPTER = CAPTIONS =
  TRANSLATE = QUICKNOTE > CLOUD > DASHBOARD. Frames from a non-owner are dropped. When the owner
  releases, the next claimant redraws; with nobody left, the screen is cleared with `0x18` only.
- **One sender thread:**
  - pending frames coalesce (latest wins);
  - captions are throttled to one frame per 2 s, translate to 1.5 s, cloud to 1 s;
  - an identical bitmap is not re-sent, saving a flash write (any touch or head event resets this,
    because the firmware may have changed screens).
- **Input routing:** taps and head gestures go to the owner only. Head-up with no owner shows the
  dashboard; head-down releases it.
- **Callers converted:** dashboard, notifications, navigation, teleprompter, AI, captions,
  QuickNote, translate, the Hebrew pipeline, and CoreManager (cloud views, welcome card,
  `displayText` / `clearDisplay`). GlassesStore brightness feedback also goes through it.
- **Dashboard** (`DashboardManager`, `DashboardDataProvider`):
  - draws only while it owns the screen with the head up;
  - network data (weather, stocks, news, health) is fetched on its own thread into caches, so
    head-up renders immediately;
  - the 30 s refresh and the auto-cycle never draw with the head down;
  - the Notes widget now shows QuickNotes instead of always "No notes yet".
- **Experimental depth by eye disparity** (`g1_depth_disparity`, off by default). Each eye gets
  the frame shifted ±(depth−5)×2 px. Unverified (review bug 12).

### Navigation (review section 5, step 1 + a bug the review missed)
- **Root cause of "the map doesn't work":** `NotificationListener.isSystemPackageToBlock()` blocks
  every package containing "google", so Google Maps' turn-by-turn notifications never reached
  NavigationManager. They were also dropped when mirroring was off or the text was empty.
  Navigation apps now have their own path: no filters, and not forwarded as phone notifications or
  Hebrew popups.
- **Second bug:** NavigationRenderer and MapRenderer drew white on black. Every other renderer draws
  black on white and the G1 path inverts bits, so on the glasses navigation would have been a fully
  lit block with dark text. Both are fixed.
- **New parser:** finds distance, instruction and ETA in any field (title, text, sub-text, big text)
  instead of assuming a layout. Hebrew and English keywords are matched on word boundaries,
  including Hebrew prefix letters. Units: m, km, mi, ft, מ', מטר, ק"מ.
- **New renderer:** the maneuver icon is the navigation app's own large icon (alpha/luminance
  thresholded), with drawn arrows as a fallback. Then a big distance, a 2-line Hebrew/RTL
  instruction, ETA and clock. Head-up overview adds a GPS trail map when enabled.
- **NavigationManager:**
  - works without GPS;
  - redraws only when instruction, distance bucket or view changes (no 3 s timer);
  - GPS is optional (`navigation_gps_trail`), uses the main Looper and is really stopped with
    `removeUpdates`;
  - releases the display when Maps/Waze removes its notification, 15 s after arrival, or after
    3 min without updates;
  - auto-activates on G1 connect (setting `navigation_enabled`, now default true).
- **Navigation screen rewritten:** Start opens Google Maps or Waze with the destination and travel
  mode. It shows live status, the glasses mirror and settings toggles.

### Hebrew rendering quality (review section 7, partial)
- No anti-aliasing or subpixel text, pure black ink, medium weight (`sans-serif-medium`) in
  HebrewTextRenderer, DashboardRenderer and the navigation/map renderers.
- `FIRSTSTRONG_RTL` paragraph direction for Hebrew text; Hebrew-aware one-line headers.
- The depth "scaling" (bilinear shrink) is removed everywhere (bug 12).
- DKGRAY replaced with black.
- Not done: bundled font, safe-area box, shared `HebrewCanvas`, golden-image tests.

### Other fixes
- QuickNotes persist across restarts (SharedPreferences); `deleteQuickNote` is exposed. No emoji in
  1-bit output.
- Phone mirror: a native clear now empties the mirror. It previously kept the stale BMP.
- `NotificationListener` reads the title with `getCharSequence` (spannable titles were lost).
- Build on Windows: `plugins/android.ts` no longer injects the Node path into
  `org.gradle.jvmargs`. A path with a space ("C:\Program Files\nodejs") broke Gradle with
  "Could not find or load main class Files.nodejs".

### Tests added (JVM, `modules/core/android/src/test`)
- `G1TransportTest`: chunk layout (51 chunks, address in chunk 0, index wrap at 256), CRC
  parameters checked against an independent CRC-32/XZ, hex helpers.
- `BmpToolsTest`: per-eye horizontal shift.
- `NavigationParserTest`: English/Hebrew layouts, word boundaries (ישר vs ישראל, exit vs exiting),
  units and distance buckets.
- `DisplayArbiterTest`: priority drop, preempt + redraw on release, clear when the last owner
  leaves, coalescing, dedupe, head-up/down routing, double-tap dismiss, caption throttle.
- JUnit 4 added to `modules/core/android/build.gradle`.

### Docs
- Byte-level protocol notes (firmware decompilation, kristopherrbyrd-hue captures, EvenDemoApp wiki)
  for phases 3–4: native dashboard `0x06`, native navigation `0x0A`, head-up action `0x08`, `0x39`
  screen ids. They are **kept outside the repo** at `C:\g1\research\G1_PROTOCOL_NOTES.md` until
  question 4 below is answered.

---

## 2. What was tested

| Check | Result |
|---|---|
| Clone, toolchain install (JDK 17, Android SDK 36, NDK 27.1, CMake, Bun) | OK |
| `bun install` (1370 packages, core module built) | OK |
| `expo prebuild --platform android` | OK (generated `android/`, Gradle 9.0.0) |
| First `gradlew assembleDebug` | **Failed before compiling**: jvmargs Node path with a space. Fixed in `plugins/android.ts` and `android/gradle.properties` |
| Second `gradlew assembleDebug` (arm64 only) | **Still running at commit time** (configuration / dependency download; it also auto-installed NDK 27.0). No Kotlin/Java has been compiled yet. |
| JVM unit tests | **Written, not run yet** (they need the Gradle build) |
| TypeScript (`bun run compile`) | **Not run yet** |
| On glasses / phone | **Not possible**: no phone attached to this PC (`adb devices` empty) |

Expect some compile errors in the first real build: about 4,000 lines were changed without a
compiler.

---

## 3. Known broken / risks

- **Unverified build** (see above). Fixing compile errors is the first task next session.
- **Pre-existing heartbeat bug, not fixed:** `G1.constructHeartbeat()` sends
  `25 06 <seq> 00 04 <seq>`. The firmware reads bytes 1–2 as a u16 LE length, so it should be
  `25 06 00 <seq> 04 <seq>`, as in the official app and the research notes. As written, the length
  only matches when seq = 0.
- **Single taps:** the research found no firmware version that sends `F5 01`. On 1.6.6 a dashboard
  single tap arrives as `22 08 00 00 02 <mode> <pane> <index>`, which the app doesn't handle.
  Dashboard widget cycling and notification paging by tap probably still don't work. The debug
  screen's F5 log will confirm on your firmware.
- Head-up action (`0x08`) is still not set explicitly (review bug 6, second half). The firmware may
  still flash its own dashboard on head-up before ours arrives. Research says `08 06 00 <seq> 03 02`
  = do nothing; this needs a device test that head-up events still arrive.
- Long-press "release to finish recording" (bug 7 / todo B001) is not addressed.
- The Navigation parser is built from documented formats, not your real drives. Record samples
  (debug toggle) on one Hebrew and one English drive and refine it.
- AI voice input is still a placeholder (no ASR on the glasses' LC3 audio).
- `HANDOFF_PROMPT.md` and `MentraOS/mobile/CLAUDE.md` still describe the wrong display model
  (review "Corrections" section). Not updated yet.
- Local-only files needed to build (not committed, gitignored):
  - `MentraOS/mobile/.env` (copied from `.env.example`);
  - a placeholder `MentraOS/mobile/google-services.json`, so Firebase analytics won't report;
  - `android/local.properties`.

---

## 4. Open questions for you

1. **Dashboard model:** keep the full-screen BMP dashboard (current, now arbitrated), or move to
   the firmware's native dashboard? With the native one, time and weather come from `0x06` and the
   Hebrew widget goes into the 376×136 map pane. That removes most dashboard flash writes and the
   head-up race. This is the decision left open in the review.
2. **Head-up action:** OK to set `0x08` to "do nothing" if a device test shows head-up events still
   arrive?
3. The review PDF is not in the repo. Should I add it (or a Markdown export) as `docs/REVIEW_2026-12.md`?
4. The protocol notes (`C:\g1\research\G1_PROTOCOL_NOTES.md`) quote short snippets from the
   firmware decompilation and other repos with no stated license. Should they go into this public
   repo as `docs/research/`, or stay local?
5. You asked to push to `main`. This repo only has `master`, so I pushed there.

---

## 5. How to build on this PC

- Tools live in `C:\g1\tools` (no admin rights needed): `jdk17`, `android-sdk`, and
  `scripts\build-debug.sh` (Git Bash: sets JAVA_HOME / ANDROID_HOME, builds arm64 debug, log in
  `C:\g1\tools\build.log`).
- The repo is at `C:\g1\repo`, deliberately outside OneDrive (sync load and Windows path-length
  limits).
- JS: `cd MentraOS/mobile; bun install; bun expo start` (Metro on 8081), then
  `adb reverse tcp:8081 tcp:8081`.
- Unit tests: `cd MentraOS/mobile/android; ./gradlew :core:testDebugUnitTest`.
