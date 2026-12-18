# Firmware facts (proven on our glasses)

Only facts checked on the real glasses with logs go here. Each entry: what was done, the raw bytes
seen, the conclusion, and the date. Protocol background: `docs/research/G1_PROTOCOL_NOTES.md`.
Tool: phone app → Developer Settings → **G1 Debug** (F5 event list, packet log, raw command sender),
or `adb logcat -s G1RAW:V` with "Raw TX/RX log" on.

| Item | Value |
|---|---|
| Glasses firmware (left / right) | _pending_: `6E 74` (sent at connect) gets no `6E` reply; try `23 74` next |
| Glasses | Even G1, serial suffix 69 (`Even G1_69_L_03AB63`, `Even G1_69_R_E3843F`) |
| Phone | Samsung Galaxy S26 Ultra (SM-S948B), Android 17 (API 37), BLE MTU negotiated 498 |
| App commit | first device session 2026-12-17, see `docs/STATUS.md` |

## 1. Which touch events arrive (review F8)

For each screen, do: single tap left, single tap right, double tap, left long press + release,
head up, head down. Record the raw RX lines from the F5 list / packet log.

| Screen | Single tap L | Single tap R | Double tap | Long press L | Head up / down | Other packets (`22 …`) |
|---|---|---|---|---|---|---|
| Idle | | | | | | |
| Firmware dashboard | | | | | | |
| Our BMP (any frame) | | | | | | |

Scripted run 2026-12-18 at the idle screen (head-up angle 60°, then 35°):

| Gesture | Raw | Notes |
|---|---|---|
| Single tap L / R | nothing | as expected for 1.6.x |
| Double tap L / R | `F5 00` from that lens | arrives reliably |
| Long press L, release | `F5 17`, then `F5 18` | firmware opens its Even AI "recording" screen |
| Long press R | nothing | |
| Head up / down | `F5 02` / `F5 03` (R) | not at a 60° angle; arrives at 35° |
| Firmware dashboard open / close | `F5 1E` / `F5 1F` (L and R) | plus R `22 0A 00 00 01 00 00 00 00 01` while it shows |

Conclusion: double tap and long press L are usable inputs; single taps are not. With head-up
action = firmware dashboard, every head-up opens the stock dashboard (`F5 1E`) and fights ours.

Unscripted observations on 2026-12-17 (raw `F5` packets; cause noted only when known):

| Raw | Lens | When / likely cause |
|---|---|---|
| `F5 02` / `F5 03` | R | Head up / head down (matches the app's HEAD UP/DOWN log) |
| `F5 0A <pct>` | L and R | Battery % per lens (e.g. L `4A` = 74, R `40` = 64); same values as `2C 01` |
| `F5 00` | R | Seen twice at 23:26 while worn; gesture unknown (double tap?) |
| `F5 1F` | L, R | Right after `F5 02` at 23:26, and during connect at 23:41 |
| `F5 11`, `F5 12 02`, `F5 12`, `F5 1E` | L/R | During connect (23:40:55–23:41:06); meaning unknown |
| `F5 08`, `F5 09 01`, `F5 0B`, `F5 0E`, `F5 0F 32` | L/R | Glasses put in the case at 23:55 (`0F 32` = case battery 50%?) |

## 2. Screen id via `0x39` (`39 04 00 00`, both lenses)

| Moment | Left reply | Right reply | Screen id |
|---|---|---|---|
| Idle, head down | | | |
| After head-up (firmware dashboard) | | | |
| While our BMP is shown | | | |
| After `0x18` | | | |

## 3. Phase 1 gate: BMP transport

G1 Debug → "Start 200 @ 1/s". Midway, walk out of Bluetooth range for ~20 s and come back.

### 3a. CRC race (found 2026-12-17)

Facts, from logs (G1Transport failure messages carry what we sent and what came back):

- The `0x16` reply echoes **our** CRC plus a status: sent `16 79 68 A2 9B`, got `16 79 68 A2 9B CA`.
  So our CRC-32 (java.util.zip.CRC32 over address + image, big-endian) is right; `CA` means the
  glasses' running CRC differed when the packet arrived.
- `0x15` chunks get no reply (write without response). The end packet `20 0D 0E` is answered with
  `20 C9` about 400–1300 ms after the last chunk (median ~430 ms, max seen 1370 ms).
- `20 C9` does **not** mean "written": the firmware compares `0x16` with the CRC of what its storage
  thread has committed so far (decomp: `ble_process_put_req.c` / `try_to_save_file.c` /
  `storage_commit_thread.c`). Full 4 KB blocks are written as they fill; the last partial block
  (file bytes 8192–9853 = the **top ~23 rows**, BMP is bottom-up) only after the end marker.
- After a `CA`, a dummy `16 00 00 00 00` is also answered `CA` while the storage thread is still
  busy, and `C9` once it is idle. Retrying `0x16` alone cannot work (it resets the state):
  resend the whole image.
- The time needed grows with how many 4 KB sectors change. Stress frames that leave the top rows
  unchanged pass with a 500 ms wait; frames that change all three sectors need about 2 s.

Runs (stress test "Quick 10"/"Start 200", chunk delay 5 ms, no-ack chunk writes; wait = pause
between `20 C9` and `0x16`):

| Run | Frames | Wait | OK / total (first try) | Notes |
|---|---|---|---|---|
| A | text only, top rows unchanged | 0 | 0 / 10 | all retries failed too |
| B | text only, top rows unchanged | 500 ms | 10 / 10 | avg 1.43 s per frame |
| dashboard | live dashboard (all sectors change) | 0 / 500 / 1000 ms | ~6/17, ~3/20, ~2/6 | same images fail repeatedly |
| D | worst case: all 3 sectors change | 1500 ms | 0 / 10 | all retries failed too |
| E | worst case | 2000 ms | 10 / 10 | avg 2.9 s, max 3.6 s |
| E2 | worst case | 2000 ms | 48 / 48 | avg 2.85 s, max 3.8 s; stopped at 48 (phone unplugged) |
| T1b | worst case, user watching | 0 | 0 / 10 (L ok on 3, R ok on 7) | left eye saw 3, right eye saw 7 |
| T2 | worst case, user watching | 2000 ms* | R 10/10, L 0/10 (L backlogged) | right eye 9/10, left none |
| T4 | worst case, user watching | 3000 ms | 10 / 10 | user saw 1/10 (display window) |
| gate | worst case, 200 planned | 3000 ms | 26 OK, then R backlogged | user saw 5/26; stopped at 49 |
| T5 | worst case | 2600 ms after end sent | 10 / 10 | ~3.0 s per frame; visual check interrupted |

\* the transport clamped every tuning value to 2000 ms until commit a388018, so the "3000 ms"
runs before it (E, E2 on 2026-12-17 were at 2000 anyway) and T2/T3 ran at 2000 ms.

Decision on 2026-12-17: wait 3000 ms after the `20 C9` reply (2000 ms + 50%). **Superseded on
2026-12-18**, see below: in practice the transport clamped it to 2000 ms, and a real 3 s wait puts
the CRC outside the display window.

### 3a-2. Display window, backlog, busy probe (2026-12-18, glasses worn, user reading the frames)

- **`C9` is not the same as "shown".** The CRC must arrive within a window counted from *sending*
  `20 0D 0E`:
  - **< ~2.0 s:** storage not finished, reply `CA`, nothing shown. A lens that answered `C9`
    showed its frame: frame 3 passed only on L and the left eye saw 3; frame 7 passed only on R
    and the right eye saw 7.
  - **2.5–2.6 s** (wait 2000 ms after the reply): right lens `C9` 10/10, right eye saw 9/10.
  - **> ~3.4 s** (wait 3000 ms after the reply): `C9` 26/26 and 10/10, but the user saw only 5/26
    and 1/10. In the 10-frame run the only frame seen had the shortest gap (3375 ms); 3383 ms and
    above were not seen.
  - **Decision:** send `0x16` **2600 ms after sending `20 0D 0E`** (`BMP_CRC_WAIT_MS`,
    `g1_bmp_crc_wait_ms`, G1 Debug → "CRC after end"). 10/10 `C9` at ~3.0 s per frame. Visual
    check of all 10 not completed: an accidental head-up interrupted it.
- **Backlog cascade:** after rejected transfers, a lens keeps writing the rejected images. The
  busy probe `16 00 00 00 00` answers `CA` until its storage is idle, then `C9`.
  - After a burst of no-wait transfers, L stayed busy for minutes because every retry was sent
    before it caught up.
  - During the 200-frame run, R fell behind after 26 frames (one frame every 3.8 s) and needed
    ~45 s after the run stopped to become idle again.
  - The transport now polls the probe (400 ms, up to 6 s) before a retry.
- **Screen id during our BMP frames is `0x10`** on both lenses (polled with `39 04 00 00` between
  frames), not `07` as the review assumed. After `0x18` it is `00`.
- **Welcome card at connect:** it failed on both lenses at 3 s (10:36, retry from idle also `CA`)
  and passed at 10:41 with the same settings. Intermittent; it is sent while the connect
  commands are still going out. Not investigated further.
- **Continuous full-screen BMPs are too much for the glasses.** The 200-frame gate (one frame
  every ~4 s, all sectors changing) overloaded the right lens's flash after ~100 s. The gate as
  written tests an unrealistic load; see docs/STATUS.md.

### 3b. Gate runs

| Run | OK | Failed | Timeouts | Recoveries | Avg / max ms | Notes |
|---|---|---|---|---|---|---|
| | | | | | | |

Pass = 200 OK at the end of the clean run; after the disconnect the next transfers succeed without
restarting the app.

## 4. Phase 2 gate: arbiter, 30 min mixed use

Notifications, dashboard head-ups, navigation, a few minutes with the head down.

| Check | Result |
|---|---|
| Stock firmware dashboard flashes over ours | |
| A frame from a feature that did not own the screen | |
| Flash writes in the head-down idle period | |
| Flash writes per hour overall | |

## 4b. Connect sequence (2026-12-17, raw log)

Every init command was answered `C9` on both lenses: `4D FB` (init), `27 00` (wear detection
off), `03 0A` (silent mode off), `18` (exit), `01 1F 01` (brightness), `04 …` (whitelist chunks).

| Sent | Reply | Meaning |
|---|---|---|
| `26 08 00 01 02 01 04 05` | `26 06 00 01 02 C9` (L and R) | Height 4 / depth 5 accepted (native screens) |
| `2C 01` | L `2C 66 4A …`, R `2C 66 40 …` | Battery 74% / 64% |
| `25 06 00 <seq> 04 <seq>` | echoed unchanged | Heartbeat (framing fix confirmed) |
| `6E 74` | none with `6E`; R sent `4E 4E 00` right after | Firmware version query: wrong command for this firmware? |
| `39 04 00 00` | `39 04 00 00 00 <id>` | `10` while our BMP frames run, `00` after `0x18` |
| (unsolicited) | R `22 0A 00 00 01 00 00 00 00 01` | Right after connect; meaning unknown |

## 5. Head-up action `0x08`

| Check | Result |
|---|---|
| `08 06 00 00 04 00` (get) reply | `08 06 00 00 04 00`: action `00` (firmware dashboard), 2026-12-18 |
| `08 06 00 01 03 02` (set do nothing) | echoed by both lenses; GET then answers `08 06 00 02 04 02` |
| After "do nothing": do `F5 02` / `F5 03` still arrive? | Yes per captures in the research notes (high confidence); to confirm in normal use |
| Does our dashboard still appear on head-up? | To confirm in normal use (the app now sets "do nothing" on every connect) |

## 6. Other VERIFY items (later milestones)

- Long-press off `26 06 00 <seq> 07 00`.
- Native dashboard map pane (`06 … 07`): stored in RAM or flash? Does head-up show it instantly?
- Does raster height (`26 … 02`) move the bitmap screen (`07`)? (M1)
- Per-eye disparity sign and step for depth (M1).
- Navigation `0x0A`: head-up switches to the panoramic map; watchdog timing.
