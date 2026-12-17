# Firmware facts (proven on our glasses)

Only facts checked on the real glasses with logs go here. Each entry: what was done, the raw bytes
seen, the conclusion, and the date. Protocol background: `docs/research/G1_PROTOCOL_NOTES.md`.
Tool: phone app → Developer Settings → **G1 Debug** (F5 event list, packet log, raw command sender),
or `adb logcat -s G1RAW:V` with "Raw TX/RX log" on.

| Item | Value |
|---|---|
| Glasses firmware (left / right) | _pending_ |
| Phone | Samsung Galaxy S26 Ultra, Android _pending_ |
| App commit | _pending_ |

## 1. Which touch events arrive (review F8)

For each screen, do: single tap left, single tap right, double tap, left long press + release,
head up, head down. Record the raw RX lines from the F5 list / packet log.

| Screen | Single tap L | Single tap R | Double tap | Long press L | Head up / down | Other packets (`22 …`) |
|---|---|---|---|---|---|---|
| Idle | | | | | | |
| Firmware dashboard | | | | | | |
| Our BMP (any frame) | | | | | | |

Conclusion: _pending_

## 2. Screen id via `0x39` (`39 04 00 00`, both lenses)

| Moment | Left reply | Right reply | Screen id |
|---|---|---|---|
| Idle, head down | | | |
| After head-up (firmware dashboard) | | | |
| While our BMP is shown | | | |
| After `0x18` | | | |

## 3. Phase 1 gate: BMP transport

G1 Debug → "Start 200 @ 1/s". Midway, walk out of Bluetooth range for ~20 s and come back.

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

## 5. Head-up action `0x08`

| Check | Result |
|---|---|
| `08 06 00 00 04 00` (get) reply | |
| After `08 06 00 00 03 02` (do nothing): do `F5 02` / `F5 03` still arrive? | |
| Does our dashboard still appear on head-up? | |

## 6. Other VERIFY items (later milestones)

- Long-press off `26 06 00 <seq> 07 00`.
- Native dashboard map pane (`06 … 07`): stored in RAM or flash? Does head-up show it instantly?
- Does raster height (`26 … 02`) move the bitmap screen (`07`)? (M1)
- Per-eye disparity sign and step for depth (M1).
- Navigation `0x0A`: head-up switches to the panoramic map; watchdog timing.
