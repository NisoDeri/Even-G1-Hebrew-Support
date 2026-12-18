# Status: 2026-12-18 (second session on the phone and glasses)

Scope and priorities: `docs/PRODUCTION_PLAN.md` (its "Decisions that override" section wins).
Personal app, one phone (Galaxy S26 Ultra), one pair of G1 glasses, `master` is the main branch.
Device facts with raw bytes: `docs/FIRMWARE_FACTS.md`.

## Where we are

- **The app runs on the phone and talks to the glasses.**
  - It starts without the MentraOS cloud or login, and the glasses reconnect on their own.
  - Init commands are acknowledged, heartbeats echoed; head, battery, case and touch events arrive.
- **Phase 1 (BMP transport): the timing is understood and fixed; the gate didn't pass as written.**
  - The glasses accept *and show* a full-screen BMP only if the `0x16` CRC is sent in a window
    counted from sending the end packet `20 0D 0E`:
    - before ~2.0 s their flash write isn't done, so the reply is `CA` and nothing is shown;
    - after ~3.4 s the reply is `C9`, but the image is not displayed.
  - Fix: send the CRC **2600 ms after the end packet** (was "3000 ms after the reply", which
    sat outside the display window). Result: 10/10 accepted at ~3.0 s per frame. The visual
    check of all 10 was interrupted by an accidental head-up. Earlier, at ~2.55 s, the right eye
    saw 9/10.
  - After a rejected transfer the transport now waits until both lenses report idle (busy probe)
    before retrying. Without this, one lens fell behind and stayed behind for minutes.
  - **The 200-frame gate (one full-screen frame every ~4 s, all sectors changing) overloads the
    glasses:** after ~100 s the right lens's flash fell behind and needed ~45 s to recover. The
    gate tests a load the app should never produce. See open questions.
- **Phase 2:** the head-up safety net is in (unit test). It hasn't been seen on the glasses yet.
- **"One screen at a time" fix (11:25).** The display was a mess: the stock dashboard, our
  dashboard and the Even AI screen all showed together. Changes, built and unit-tested
  (28/28); the connect sequence was checked in the logs:
  - **Head-up action "do nothing"** (`08 06 00 <seq> 03 02`) is set on every connect while our
    dashboard is active, and restored to the firmware dashboard when ours is turned off. This
    was verified with GET (`… 04 00` → `… 04 02`).
  - **The Even AI screen after a left long press** is closed with `0x18` at once (press and
    release) when the app's AI feature isn't using it. The owner of the screen is then redrawn.
  - **A frame that's no longer wanted is never shown.** The transport asks the arbiter right
    before the CRC (the step that makes the glasses show the image). If the owner was released
    meanwhile (e.g. head down during the ~3 s dashboard transfer), the CRC is skipped and the
    state reset. Counted as "cancelled", not "failed".
  - **No welcome card at connect.** It collided with the connect commands and flashed.
  - Not changed: the ~3 s it takes a full-screen BMP to appear (firmware limit).

## Changed today (2026-12-18)

- **G1Transport** (commits `a388018` and the next one):
  - The CRC is sent 2600 ms after the end packet. This is `BMP_CRC_WAIT_MS`, and the
    `g1_bmp_crc_wait_ms` setting now counts from sending `20 0D 0E`.
  - Fixed a bug: every tuning value was clamped to 2000 ms, so yesterday's "3000 ms default" was
    really 2000 ms. The clamp is now 10 s.
  - After a failure: `20 0D 0E`, then the busy probe `16 00 00 00 00` every 400 ms (up to 6 s)
    until both lenses answer `C9`, then the retry. The log shows how long that took.
  - An image that fails even after the retry is saved to
    `Android/data/com.mentra.mentra/files/g1_bmp_fail/<crc>.bmp` (max 20).
- **G1 Debug:** the "CRC after end" presets are now 0 / 2.0 / 2.3 / 2.6 / 3.0 s.
- From yesterday night (no phone): stress-test sector selector; `liblc3` 16 KB alignment.

## What was tested today

| Check | Result |
|---|---|
| Build, JVM unit tests (27), TypeScript | OK, 27/27, 1 pre-existing tsconfig error |
| CRC early (no wait), user watching | 0/10 accepted; each lens showed exactly the frames it accepted |
| CRC ~2.55 s after end | Right 10/10 accepted, right eye saw 9/10; left 0/10 (still backlogged) |
| CRC ~3.4 s after end | 10/10 and 26/26 accepted, user saw only 1/10 and 5/26 |
| CRC 2.6 s after end | 10/10 accepted, ~3.0 s per frame; visual check interrupted |
| 200-frame gate at ~3.8 s per frame | Right lens backlogged after 26 frames; stopped at 49 |
| Screen id during our frames (`39 04 00 00`) | `0x10` on both lenses (not `07`); `00` after `0x18` |
| Walk out of range / reconnect | Not run |

## Known issues / risks

- **Full-screen frames take ~3 s each** (chunks ~0.35 s + 2.6 s until the CRC) and can't go faster
  without breaking the window. Captions or a teleprompter at one frame every 1.5–2 s won't work
  with full-screen BMPs. Options: change only part of the image (fewer 4 KB sectors), or use the
  firmware's own screens for fast content (teleprompter `0x09`, navigation `0x0A`).
- **Sustained BMP load overloads the glasses' flash.** Keep full-screen BMPs to events
  (head-up, notification, page change), never a steady stream.
- **The welcome card at connect fails intermittently** (it collides with the connect commands).
  Low priority: drop it or send it a few seconds after connect.
- **A dashboard frame can land after head-down** (a transfer in flight finishes after the clear).
- **Android 17 16 KB page size:** four third-party libraries are still 4 KB aligned
  (onnxruntime ×2, android-vad, MediaPipe tasks-audio); fix with M4/M6. `liblc3` is fixed.
- **Firmware version unknown:** `6E 74` gets no `6E` reply (the right lens sends `4E 4E 00`).
  Try `23 74`.
- **Tooling:**
  - adb dropped twice during the session; restarting the adb server fixed it.
  - USB tethering on the phone switched on at one point.
  - mobile-mcp's swipe is refused on this Samsung, so scroll with `adb shell input swipe`.

## Next (needs you, one short check)

Gestures are done (`FIRMWARE_FACTS.md` §1). One final check in normal use, no test screens:
look up (only our dashboard, ~3 s later), look down (it goes away, nothing appears late),
long-press left (no Even AI left on screen), double tap (dismisses). Then the out-of-range walk.

## Plan (who does what)

1. ~~Install, Metro, check the app.~~ Done.
2. ~~Pair the glasses.~~ The bond was reused.
3. ~~BMP CRC fix.~~ Done: 2.6 s after the end packet, plus idle-wait recovery.
4. You + Claude: the short checks above (gestures, dashboard, walk out of range).
5. Claude: sector-aware frames (send only what changed) and "no steady BMP stream" rules for
   features. Then phase 2 gate (30 min mixed use, standalone build).
6. Then M1 height/depth, M2 notifications, … as in the production plan.

## Open questions (planning chat)

- **Phase 1 gate redefinition:** "200 full-screen BMPs at one per second" can't pass on this
  firmware: one frame takes ~3 s, and sustained load overloads the flash. Proposal: 50 frames at
  one per 5 s with zero failures, plus the out-of-range recovery. OK?
- **Captions and teleprompter:** given ~3 s per full-screen frame, should they use the firmware's
  own text screens, with Hebrew only where needed, or partial-image updates?
