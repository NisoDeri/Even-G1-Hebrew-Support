# Status: 2026-12-18 (after the first session on the phone and glasses)

Scope and priorities: `docs/PRODUCTION_PLAN.md` (its "Decisions that override" section wins).
Personal app, one phone (Galaxy S26 Ultra), one pair of G1 glasses, `master` is the main branch.
Device facts with raw bytes: `docs/FIRMWARE_FACTS.md`.

## Where we are

- **The app runs on the phone and talks to the glasses.**
  - It starts without the MentraOS cloud or login. The glasses reconnected on their own: Android
    still had both lenses bonded from the earlier build.
  - Both lenses connect, every init command is acknowledged (`C9`), heartbeats are echoed (the
    framing fix works), and head up/down, battery and case events arrive.
- **Phase 1 (BMP transport): main bug found and fixed, gate not run yet.**
  - Most BMP transfers were rejected at the CRC step (`16 … CA`). Cause: the glasses answer the end
    packet (`20 C9`) before their storage thread has written the image to flash; the CRC is checked
    against what has been written so far. Fix: wait before sending the CRC. Default is now 3000 ms:
    2000 ms passed 58/58 worst-case frames, 1500 ms passed 0/10; +50% margin. Details:
    `docs/FIRMWARE_FACTS.md` §3a.
  - Not run yet: the 200-image gate with the walk-out-of-range part (needs you).
- **Phase 2:** the head-up safety net is in. It has a unit test but hasn't been seen on the
  glasses yet.
- **Next:** see "What I need from you".

## Changed in this session

- **Local start, no MentraOS cloud or login** (`src/app/index.tsx`, `src/services/MantleManager.ts`).
  - The MentraOS server answered HTTP 522, and the plan already says "no account, no cloud".
  - Startup now skips the version check, login and token exchange. `mantle.init({cloud: false})`
    still pushes the local settings to the native core and subscribes to glasses events.
  - The cloud path is kept: `EXPO_PUBLIC_USE_MENTRA_CLOUD=1` brings it back.
- **G1Transport:**
  - Failure messages now say what we sent and what came back on each lens, the chunk replies,
    and per-phase timing (`chunks …ms, end@…, crc@…, done@…`). Success logs carry the timing too.
  - The reset sequence's replies are logged.
  - Pacing settings are read for every transfer:
    - `g1_bmp_chunk_delay_ms` (default 5);
    - `g1_bmp_crc_wait_ms` (default **3000**, `G1Transport.BMP_CRC_WAIT_MS`);
    - `g1_bmp_chunk_ack` (default off).
- **G1 Debug screen:** "Pacing" controls in the stress-test card (chunk delay, wait before CRC,
  acked chunk writes).
- **Stress test (`G1StressTest`):**
  - Every frame now rewrites all three 4 KB flash sectors (worst case), because write time grows
    with the number of changed sectors.
  - It claims SYSTEM for the whole run.
  - Fixed a race: two quick starts used to stop both runs with 0 sent.
  - "Test frames change" selector (setting `g1_stress_sectors`: all / top / middle / bottom /
    text) to measure write time per sector. Built, not yet run on the glasses.
- **DisplayArbiter:** head-up timeout. With no head event for 20 s after a head-up, the head is
  treated as down: the dashboard is released and the screen cleared. Glasses lying on the desk had
  kept the dashboard "up" and rewriting flash every 15 s. Wear detection is switched off at connect,
  so there is no "not worn" event to use instead. New unit test.
- **Docs:** `docs/FIRMWARE_FACTS.md` filled in:
  - phone and glasses identity;
  - unscripted `F5` events;
  - the CRC race with every run;
  - the connect sequence replies.

## What was tested

| Check | Result |
|---|---|
| Debug build (arm64) | OK |
| JVM unit tests (incl. new head-up timeout test) | 27/27 pass |
| TypeScript | 0 source errors; 1 pre-existing tsconfig types error |
| App on S26 Ultra (Android 17) | Starts locally, connects both lenses, home and settings screens work |
| BMP, no wait (old behaviour) | Welcome card always `CA`; stress frames 0/10; dashboards about 1/3 OK |
| BMP, 500 ms wait | Stress frames with unchanged top rows 10/10; dashboards still mostly fail |
| BMP, 1500 ms wait, worst-case frames | 0/10 |
| BMP, 2000 ms wait, worst-case frames | 58/58 (avg 2.85 s, max 3.8 s per frame) |
| BMP, 3000 ms wait (new default) | **Not run on the glasses yet** (phone unplugged); on-phone setting is still 2000 |
| Head-up timeout | Unit test only |
| Phase 1 gate (200 + walk out) / phase 2 gate | Not run |

## Known issues / risks

- **Frames are slow now:** about 3.8 s for an image that changes everything.
  - The glasses show the new image only when the CRC packet is processed, so the dashboard
    appears that long after head-up.
  - Next step: scale the wait with the number of 4 KB sectors that changed versus the last image
    each lens accepted. Identical image = no transfer; only the bottom rows changed = short wait.
  - Captions at one frame every 1.5–2 s won't fit until then.
- **On the phone, `g1_bmp_crc_wait_ms` is stored as 2000** (from the experiments): the new
  3000 ms default only applies to a fresh install. Set "3s" in G1 Debug → Pacing before the gate.
- **A dashboard frame can land after head-down.** A transfer that was already running when the head
  went down finished after the clear (seen 23:15:13), so the image briefly showed and a flash write
  happened with the head down. Phase 2: the arbiter should not start or finish a frame for an owner
  that was released.
- **Dashboard refresh:** every 15 s while it owns the screen, and each refresh is a full flash
  write. The head-up timeout caps this at about one refresh per head-up.
- **Android 17 16 KB page size.** On install the system warns that the native libraries aren't
  16 KB aligned, and the app runs in compatibility mode.
  - Checked with `llvm-readelf` on the APK: only 5 libraries are really misaligned (4 KB LOAD
    segments). The "unknown error" lines for the other ~40 are noise: they are 16 KB aligned.
  - **Fixed:** `liblc3.so`, ours, the glasses-microphone decoder. Linker flag
    `-Wl,-z,max-page-size=16384` in `lc3Lib/.../liblc3/CMakeLists.txt`; verified `0x4000`.
  - **Still misaligned (third-party):**
    - `libonnxruntime.so` and `libonnxruntime4j_jni.so`: onnxruntime is pinned to 1.17.1 in
      `modules/core/android/build.gradle` for sherpa-onnx 1.12.8 and Silero VAD;
    - `libvad_jni.so`: android-vad 2.0.9;
    - `libtask_audio_jni.so`: MediaPipe tasks-audio.
  - These belong to captions and VAD (M4) and local AI (M6), where the plan replaces or upgrades
    them. Upgrade them there, not now.
- **Firmware version unknown:** `6E 74` gets no reply on this firmware. Try `23 74` in G1 Debug
  → Raw command.
- Some MentraOS screens still call the cloud and show error banners ("APPLETS: Failed to get
  applets"). Harmless; they get hidden in M5.
- Tooling notes for this PC:
  - mobile-mcp's swipe is refused on this Samsung, so scroll with `adb shell input swipe`.
  - `uiautomator dump` is killed while mobile-mcp holds the UI automation session.
  - screen-buffer MCP works after a Claude Code restart: this session started before its fix.

## What I need from you (next session)

1. **Setup:**
   - Connect the phone by USB.
   - Take the glasses out of the case (arms open) and keep them near the phone.
   - Don't use the phone while I run tests.
2. **Key experiment first (about 5 min, glasses on):** does the image appear even when the
   CRC check answers `CA`?
   - From the decompiled firmware, the storage thread loads the image for display when it
     processes `0x16`, after writing everything queued. So an early `0x16` may give `CA` and
     still show the right image.
   - Run stress frames at wait 0 and at 3 s. You read out the frame counter you see.
   - If the frames show at wait 0: latency-sensitive owners (captions, teleprompter) can skip
     the wait, with verified frames only where it matters.
   - If not: make the wait depend on which sectors changed. The new "Test frames change"
     selector (all / top / mid / bottom / text) measures the time per sector.
3. **Phase 1 gate (about 15 min):** I set the wait to 3 s and press "Start 200". When I say so,
   walk out of Bluetooth range for about 20 s, then come back.
4. **Wear the glasses:**
   - Confirm the images actually show: the dashboard on head-up and the stress frames.
   - Do the scripted gestures for `docs/FIRMWARE_FACTS.md` §1–2 (single tap L/R, double tap,
     long press, head up/down); I'll call each one.

## Plan (who does what)

1. ~~Claude: install the APK, start Metro, check the app.~~ Done.
2. ~~You: pair the glasses.~~ Not needed: the bond from the earlier build was reused.
3. Claude: BMP CRC fix. **Done** (3 s default). Next: confirm 3 s on the glasses, then the
   sector-aware wait.
4. You + Claude: phase 1 gate (200 images + walk out of range).
5. You + Claude: firmware checks 1–2 (gestures, `0x39` screen ids), firmware version.
6. You: phase 2 gate (30 min mixed use, standalone build; needs the 16 KB alignment check).
7. Claude + you: head-up `0x08` test, then M1 height/depth, M2 notifications, … as in the
   production plan.

## Open questions

- Is a ~3–4 s delay before our dashboard appears acceptable until the sector-aware wait lands, or
  should the firmware dashboard show meanwhile? (Planning chat)
