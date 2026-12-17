# Status: 2026-12-17 (evening)

Scope and priorities: `docs/PRODUCTION_PLAN.md` (its "Decisions that override" section wins).
Personal app, one phone (Galaxy S26 Ultra), `master` is the main branch.

## Where we are

- **M0 = review phases 0–2: code done and built, not yet tested on the glasses.**
  - Phase 0 (instrumentation): `G1Debug` + G1 Debug screen.
  - Phase 1 (`G1Transport`): serialized writer per lens, write callbacks awaited, reply
    correlation, `C9` checks, reset + retry.
  - Phase 2 (`DisplayArbiter`): one display owner, coalescing, caption throttle, dedupe, input
    routing.
  - Commit `09ab299` has the details; they are also listed below.
- **Build is green** on this PC:
  - `assembleDebug` succeeds (arm64 APK).
  - `:core:testDebugUnitTest`: **26/26 pass**.
  - `bun run compile` (TypeScript): **0 errors in source files**. One config-level error remains,
    and it predates this work: `tsconfig.json` lists `"types": ["react-native"]`, which RN 0.83 no
    longer provides as a type library.
- **Next:** install on the phone and run the device checks in `docs/FIRMWARE_FACTS.md` (needs you,
  see "What I need from you").

## Changed since commit 09ab299

- **Heartbeat framing fixed:** it is now `25 06 00 <seq> 04 <seq>`. The old `25 06 <seq> 00 …` only
  had a valid length when seq = 0. Covered by `G1PacketTest`.
- **Phase 1 gate tool:** `G1StressTest`, plus a card on the G1 Debug screen ("Start 200 @ 1/s",
  "Quick 10", "Stop").
  - It sends numbered full-screen frames through the arbiter (owner SYSTEM) and waits for each
    transfer's acked result.
  - It shows OK / failed / timeouts / recoveries and avg / max ms.
  - It keeps running through a disconnect, so the out-of-range test can be measured.
  - New native functions: `startG1StressTest`, `stopG1StressTest`. Status is included in `getG1Debug`.
- **G1 Debug `0x39` preset fixed:** now `39 04 00 00`. A bare `39` fails the firmware's length
  check and gets status `FF`.
- **Docs:**
  - `docs/REVIEW_2026-12.md` and `docs/PRODUCTION_PLAN.md` added (from the planning chat).
  - `docs/research/G1_PROTOCOL_NOTES.md` rewritten in our own words with source links and no
    copied code.
  - `docs/FIRMWARE_FACTS.md` template for the device checks.
  - `.claude/skills/g1-display/SKILL.md` (project skill).
  - `HANDOFF_PROMPT.md` replaced by a pointer to `docs/`; it no longer holds the device serial,
    old local paths or the wrong display model.
  - `MentraOS/mobile/CLAUDE.md` corrected: one screen at a time instead of "two layers",
    arbiter/transport rules, crisp rendering, Windows build commands.

## Developer environment (this PC, not in the repo)

- **Repo:** `C:\g1\repo`, outside OneDrive. A shortcut in the Desktop `g1` folder opens it.
- **Tools** in `C:\g1\tools`: JDK 17, Android SDK 36 (+ NDK 27.0/27.1, CMake), scrcpy 5.1,
  `scripts/build-debug.sh`.
- **User environment variables:** `JAVA_HOME`, `ANDROID_HOME`, `ANDROID_SDK_ROOT`, and `ADB`
  (points scrcpy at the SDK's adb). `PATH` gained `platform-tools`, `jdk17\bin` and `scrcpy`.
- **Claude Code, installed at user scope:**
  - Plugin `expo@claude-plugins-official`.
  - MCP servers `mobile-mcp` (`cmd /c npx -y @mobilenext/mobile-mcp@latest`), `screen-buffer`
    and `playwright` (`cmd /c npx -y @playwright/mcp@latest --isolated`).
    screen-buffer is installed with
    `uv tool install --link-mode copy --with "mcp>=1.25,<2" screen-buffer-mcp` and runs as
    `~/.local/bin/screen-buffer-mcp.exe`. Version 2.1.0 crashes with `mcp` 2.x, and uv's hard links
    fail in this profile, so `UV_LINK_MODE=copy` is set. `MCP_TIMEOUT=60000` gives servers more
    start time.
  - Skills `taste`, `extract-taste`, `evenhub-app-ui`, `evenhub-pixel-icons` (MIT; reviewed
    before install: no network or exfiltration code).
  - MCP servers and the plugin load only after Claude Code restarts.
- **Local-only, gitignored files needed to build:**
  - `MentraOS/mobile/.env` (copy of `.env.example`);
  - a placeholder `MentraOS/mobile/google-services.json`, so Firebase analytics won't report;
  - `MentraOS/mobile/android/local.properties`.

## What was tested

| Check | Result |
|---|---|
| Debug build (arm64) | OK (`app-debug.apk`, 190 MB) |
| JVM unit tests: transport chunk/CRC, heartbeat, BMP shift, nav parser, arbiter (9 scenarios) | 26/26 pass |
| TypeScript | 0 source errors; 1 pre-existing tsconfig types error |
| On phone / glasses | **Not yet**: no phone connected |

## Known issues / risks

- Nothing has run on the phone or glasses yet. Expect runtime issues the JVM tests can't see:
  BLE timing, permissions, Expo module wiring.
- Single taps probably never arrive as `F5 01`: the research found that on 1.6.6 a dashboard tap
  shows up as `22 08 00 00 02 …`. Dashboard widget cycling and notification paging by tap depend on
  the device check.
- The head-up action (`0x08`) is not set yet, so the firmware dashboard may still flash before ours
  on head-up (gate step 5).
- The long-press "release to finish recording" issue (B001) is not addressed yet.
- The debug APK loads its JS from Metro over USB. Tests away from the PC (30 min mixed use, a drive)
  need a standalone build with the JS bundled; I'll build one when we get there.
- The navigation parser still needs real Hebrew and English Google Maps samples (debug toggle
  "Record navigation samples").

## What I need from you

1. **Phone:**
   - Turn on Developer options: Settings → About phone → Software information → tap Build number
     7 times.
   - Turn on USB debugging.
   - Connect the phone to this PC by USB and accept "Allow USB debugging" (tick "Always").
2. **Glasses:** charge them. Force-stop the official Even app: only one app can connect to the
   glasses at a time.
3. **Claude Code:** restart it from `C:\g1\repo`, so the MCP servers, the Expo plugin and the
   project skill load. Run `/mcp` and check that `mobile-mcp`, `screen-buffer` and `playwright`
   show as connected.

## Plan (who does what)

1. Claude: install the APK, start Metro, check the app with mobile-mcp. You grant permissions
   (notifications, nearby devices, location, microphone, calendar, battery "unrestricted").
2. You: pair the glasses in the app. Claude watches logcat.
3. You + Claude: firmware checks 1–2 in `docs/FIRMWARE_FACTS.md`. You do the gestures; Claude reads
   the bytes.
4. You: phase 1 gate (stress test + walk out of range). Claude records the result.
5. You: phase 2 gate (30 min mixed use, standalone build).
6. Claude + you: head-up `0x08` test, then set it if `F5 02`/`03` still arrive.
7. Then M1 height/depth (`DisplayGeometry` + calibration screen), M2 notifications, M3 dashboard
   (native-dashboard spike first), M4 captions, …, as in the production plan.

## Open questions

- None blocking. The dashboard model will be decided by the native-dashboard spike after the
  phase 2 gate (planning chat's answer 1).
