# G1 BLE protocol notes

Byte-level facts this app relies on, collected 2026-12-17. They are written in our own words from
four sources; no code was copied from them. Anything marked **VERIFY** must be confirmed on the
glasses and recorded in `docs/FIRMWARE_FACTS.md` before code depends on it.

Sources (read for protocol facts only, see "Licences" at the end):

- **FW**: firmware decompilation, [JohnRThomas/even_realities_decomp](https://github.com/JohnRThomas/even_realities_decomp)
  (`src/app/ble_process_put_req.c`, `ble_process_get_req.c`, `ble_process_req_dispatch.c`,
  `ui_navigation_task.c`, `navigation_*_display.c`, `gui_bitmps_merge_draw.c`, `deal_event_to_phone.c`,
  `key_event_thread.c`, `imu_fusion_thread.c`). Firmware version not stated in that repo.
- **CAP/DEV**: HCI captures of the official app and device tests on firmware 1.6.6, in
  [kristopherrbyrd-hue/even-g1-acess-center-1](https://github.com/kristopherrbyrd-hue/even-g1-acess-center-1)
  (`docs/FINDINGS-*.md`, `docs/protocol-reference.md`, `lib/services/nav_replay_data.dart`).
- **WIKI**: [JohnRThomas/EvenDemoApp wiki, "Even Realities G1 BLE Protocol"](https://github.com/JohnRThomas/EvenDemoApp/wiki).
- **CODE**: working senders in [radioegor146/even-utils](https://github.com/radioegor146/even-utils)
  (dashboard packets) and ayroblu/bazel-demo `g1-app` (turn ids; folder since removed from `main`).
- The official [EvenDemoApp](https://github.com/even-realities/EvenDemoApp) is vendored in this repo
  under `EvenDemoApp/` (BSD-2) and is the reference for BMP, heartbeat and `0x4E`.

## 1. General rules

- **Two connections.** Nordic UART service, one GATT connection per lens. The right lens is master.
  The master relays only settings-type commands to the left lens; display content (`0x06`, `0x0A`,
  `0x15`, `0x4E` text, `0x52`) is never relayed, so send it to **both** lenses. MTU 251 (largest
  official packets are ~195 bytes).
- **Length field.** Newer commands put the total packet length (opcode included) in bytes 1–2 as
  **u16 little-endian**, and the firmware checks it: `06 08 0A 1E 25 26 39 50 52 53`. Older commands
  have no length: `01 0E 15 16 18 20 3F 4B 4E`. What a length mismatch does depends on the command:
  `0x0A`, `0x08`, `0x50` are dropped silently; `0x26`, `0x52`, `0x53` reply `CA`; `0x39` replies
  status `FF`; `0x06` replies an error frame.
- **Status bytes.** `C9` ok, `CA` failed, `CB` "chunk accepted, send more" (`0x4E`). The `0x06` and
  `0x0A` families use `00` ok / `01` error instead.
- **Shared reassembly state.** Three multi-packet receivers share the same "total / next index"
  counters: dashboard map pane (`06 … 07`), navigation overview image (`0A … 02`) and streaming text
  (`52 … 02`). Never interleave two of these on the same lens; finish one first.
- **Heartbeat.** `25 06 00 <seq> 04 <seq>`; the reply echoes it. (Fixed in this repo on 2026-12-17:
  the old code had `25 06 <seq> 00 …`.)

## 2. BMP images (`0x15`, `0x20`, `0x16`)

Covered in `.claude/skills/g1-display/SKILL.md` and implemented in `G1Transport.kt`. Summary:
194-byte chunks `15 <idx>`, chunk 0 carries address `00 1C 00 00`; end `20 0D 0E` → `20 C9`; CRC
`16 <crc32 big-endian>` over address+image → byte 5 `C9`. Each transfer is a flash write.

## 3. `0x39` — current screen of one lens

- Request: `39 04 00 <seq>` (or `39 05 00 <seq> 01`, which the official app sends before navigation).
  A bare `39` gets status `FF`.
- Reply (6 bytes): the first 5 request bytes echoed, then byte 5 = screen id (`00` when idle). Each
  lens answers for itself; on 1.6.6 the two lenses gave different values once. **VERIFY**.
- Screen ids: `00` idle · `04` ANCS notification · `05` message popup · `06` dashboard · `07` bitmap ·
  `09` teleprompter · `0A` navigation · `0B` translate · `0C` QuickNote · `0E` onboarding ·
  `0F` height/depth adjust · `10` Even AI (also what remains after `0x4E` text) · `11` head-up angle
  setup · `12` prompt (`0x51`) · `13` transcribe (`0x52`) · `14` Even AI v2 (`0x54`).

## 4. `0x08` — head-up action

- Set: `08 06 00 <seq> 03 <v>`, to both lenses (the official app writes R and L ~10–20 ms apart).
  `v = 00` shows the firmware dashboard on head-up, `v = 02` does nothing; `01` is accepted but
  unexplained; `≥ 03` is dropped. The reply echoes the request.
- Get: `08 06 00 <seq> 04 00` → reply byte 5 = current value.
- The value is stored in flash and survives reboots.
- With `v = 02`, `F5 02` / `F5 03` are still sent (DEV). **VERIFY** on our firmware: that is the
  condition for setting it in this app.

## 5. `0x26` — settings and gestures

Request `26 <len16> <seq> <sub> <params…>`; reply is always a 20-byte frame
`26 06 00 <seq> <sub> <C9|CA>` + zeros. `CA` for bad length, `sub ≥ 09` or a parameter out of range.

| Sub | Params | Meaning | Range |
|---|---|---|---|
| `02` | preview, height, depth | display height/depth for native screens; send preview 1 while dragging, then preview 0 to commit | height ≤ 8, depth ≤ 9 |
| `04` | gear | brightness | ≤ 0x3F |
| `05` | action | double-tap action: `00` close/none, `02` translate, `03` teleprompter, `04` dashboard, `05` transcribe | ≤ 5 |
| `06` | `00`/`01` or `02 cc` | ambient-brightness enable / coefficient (70–100) | |
| `07` | `00`/`01` | left long-press (Even AI): `00` disabled (meaning from WIKI only, **VERIFY**) | ≤ 1 |
| `08` | `00`/`01` | microphone on head-up | |

Read-backs: `3F <sub>` → `3F <sub> C9 <value>` for subs 05–08; `3B` → `3B C9 <height> <depth>`.
Long press only starts a feature when the lens is idle or on the dashboard.

## 6. `0x06` — native dashboard

Header `06 <len16> <seq> <type>`. Chunked types (`03` schedule, `04` stocks, `05` news, `07` map pane)
continue with `<total u16 LE> <index u16 LE, 1-based>` and a part of one reassembled message whose
first three bytes are `<dashboard mode> <pane> <pane display mode>`, so these also switch mode/pane.

- **Time + weather (`01`, 22 bytes):** epoch seconds (u32 LE) at 5–8, epoch milliseconds (i64 LE) at
  9–16, weather icon id at 17, temperature °C at 18, unit at 19 (`00` C / `01` F), clock at 20
  (`00` 24 h / `01` 12 h), one unknown byte at 21. Both timestamps must be **local wall-clock time
  encoded as if UTC** (DEV). Reply `06 16 00 <seq> 01 00`.
  Weather ids (WIKI): `00` none, `01` night, `02` clouds, `03` drizzle, `04` heavy drizzle, `05` rain,
  `06` heavy rain, `07` thunder, `08` thunderstorm, `09` snow, `0A` mist, `0B` fog, `0C` sand,
  `0D` squalls, `0E` tornado, `0F` freezing, `10` sunny.
- **Mode + pane (`06`, 7 bytes):** `06 07 00 <seq> 06 <mode> <pane>`. Mode `00` full, `01` dual,
  `02` minimal. Pane `00` notes, `01` stocks, `02` news, `03` calendar, `04` map. Changing mode
  discards an uploaded map.
- **Map pane image (`07`).** 1 bit per pixel, row-major, **LSB first** (bit 0 = leftmost pixel of a
  byte), lit = 1. Size depends on mode: full 296×136 (5032 bytes), dual 376×136 (6392 bytes). Upload
  = one message `<mode> 04 02 01 <bitmap>` whose total length must be exactly 5036 / 6396 bytes, cut
  into ~180-byte parts (9-byte packet header). Then a single "show" packet (144 bytes, total 1,
  index 1): `<mode> 04 03 <cursor x u16 LE, even> <cursor y u16 LE> <32×32 cursor, 128 bytes>`;
  x ≤ 264 (full) / 344 (dual), y ≤ 104. Every accepted packet gets a 10-byte reply ending in `00`;
  a missing reply means failure. Send to both lenses and wait for both replies before the next
  packet. Only 1 bit per pixel (no dim layer). Whether this image is kept in RAM or flash: **VERIFY**.
- **Side effect to avoid:** a `03` schedule packet without records sets mode = full, pane = notes.
- **Disconnect without periodic dashboard data?** Claimed by even-utils' README; no such watchdog
  was found in the decompilation. Unresolved. Sending time on every connect is cheap anyway.

## 7. `0x0A` — native navigation

All sub-commands: `0A <len16> <seq> <sub>`, one seq counter shared by all subs, both lenses. Replies
use `00`/`01`; the right lens sends its replies for init, trip status and last image chunk **later**
(when its nav task runs), and middle image chunks get no reply.

| Sub | Packet | Notes |
|---|---|---|
| `00` init | `0A 06 00 <seq> 00 01` | resets nav state, screen id becomes `0A` |
| `01` trip status | `<turn id> <x u16 LE> <y u16 LE>` + 5 NUL-terminated UTF-8 strings | strings: time remaining (≤ 23 chars), distance remaining (≤ 23), road name (≤ 63), distance to turn (≤ 23), speed (≤ 23). One over-long string rejects the packet. x ≤ 488, y ≤ 136 = marker on the panoramic map |
| `02` overview image | `<total u16> <index u16, 1-based>` + data | 136×136, two layers of 2312 bytes (17 bytes/row, LSB first) = 4624 bytes. Exactly 4624 → raw; otherwise RLE pairs `<count> <value>` that **must decode to ≤ 4624 bytes** (the decoder has no bound check) |
| `03` panoramic map | `<total u16> <index u16> <1 byte>` + data | 488×136, two layers of 8296 bytes (61 bytes/row) = 16592 bytes raw, cut into ~185-byte chunks (not one row per packet). Use ≥ 2 packets |
| `04` sync | `0A 06 00 <seq> 04 <n>` | send **1×/s**; reply echoes n while nav runs, `00` when it does not. Avoid n = 0 |
| `05` exit | `0A 06 00 <seq> 05 01` | |
| `06` arrived | `<status> <prompt UTF-8 ≤ 63>` | `01` arrived page, `02` arrived + auto-exit after 5 s |

- **Layers are brightness, not image + mask:** first layer pixels draw dim (2/15), second layer
  bright (15/15). Put the foreground (route, arrow, Hebrew text) in the **second** layer.
- **Watchdog:** about 10 s after init without a sync, or ~18 s after the last sync, the firmware
  shows "service lost" and closes navigation.
- The nav screen only leaves "loading" after a complete overview image **and** a complete panoramic
  map arrived since init. After that, trip status / images can be updated independently.
- Head-up on the nav screen switches it to the panoramic map (FW control flow, **VERIFY**).
- Strings use the firmware font (no Hebrew), so Hebrew street names go into the bitmaps.
- Pacing that a third party measured as stable: packet *i* to right, 10 ms, same packet to left,
  20 ms, extra 50 ms every 10 pairs. Unpaced bursts dropped a lens.
- Official order: (optional `39 05 00 <seq> 01`) → `50 06 00 00 01 01` (dashboard lock, right lens)
  → init → sync → trip status → overview image → panoramic map → sync every second → exit.
- Turn ids `01`–`23`: `01` arrive marker, `02` straight, `03` right, `04` left, `05` slight right,
  `06` slight left, `07` sharp right, `08` sharp left, `09` U-turn left, `0A` U-turn right, `0B` merge,
  `0C`–`1F` roundabout variants (lane × direction, enter/exit), `20` right off-ramp, `21` left off-ramp,
  `22` slight right at fork, `23` slight left at fork.
- `50 06 00 00 01 01` (right lens only) sets a temporary "dashboard lock": while set, head-up does
  not open the dashboard and the glasses send the same packet to the phone instead.

## 8. Text screens

- **`0x18` exit:** 1 byte, reply `18 C9`. Not relayed; send to both lenses.
- **`0x4E` text / Even AI:** `4E <seq> <total> <index 0-based> <status> <pos u16 big-endian>
  <page> <max page> <UTF-8 ≤ ~176–191 bytes>`. Status high nibble: `3` AI streaming, `4` AI done,
  `5` manual scroll, `6` network error, `7` plain text; low nibble `1` = new screen. Keep the whole
  text ≤ 480 bytes. Leaving the `10` (Even AI) screen can leave it half torn down, which is why this
  app clears with `0x18` only.
- **`0x52` streaming text (transcribe screen `13`):** control `52 06 00 <seq> 01 <a>` (`01` start with
  clock, `02` start plain, `03` suspend, `04` resume, `00` stop). Text: `52 <len16> <seq> 02 <total u16>
  <index u16> <b9> <cursor> <dim count> <UTF-8>`; the reassembled text (≤ 512 bytes) replaces the
  screen. Send it as **one** packet (total 1, index 1); sending packet 2 of 2 alone is an order error.
  The firmware wraps by character and does not scroll.
- **`0x53` keepalive:** `53 06 00 <seq> 03 00` (reply byte 5 `C9` while transcribe is up). The
  transcribe screen closes after ~30 s without a valid `0x52`/`0x53`. A bare `53` is rejected.

## 9. Events from the glasses

`F5 <code> [value]`:

| Code | Meaning | Confidence |
|---|---|---|
| `00` | double tap while a feature is shown (close) | high |
| `01` | single tap | **never seen on 1.6.6**; claimed only by docs |
| `02` / `03` | head up / down (right lens), also with head-up action = do nothing | high |
| `04` / `05` | triple tap: silent on / off | high |
| `06` / `07` | worn / not worn | high |
| `08` / `0B` | in case lid open / closed | high |
| `09 v`, `0E v` | glasses / case charging | medium |
| `0A pct`, `0F pct` | glasses / case battery | high |
| `12 lvl` | brightness level | medium |
| `17` / `18` | left long-press start / release | high |
| `1E` / `1F` | firmware dashboard shown / closed | high |
| `20` | double tap delegated to the phone (when the double-tap action is translate, teleprompter or transcribe); arrives 1–6 s late | high |

Other unsolicited packets: `21 …` right long-press release (QuickNote audio list); `22 0A 00 00 01
<unread> <lowPower> <mode> <pane> <page>` on head-up; **`22 08 00 00 02 <mode> <pane> <index>` when
a single tap advances a dashboard pane** (panes 0–3, not the map). That last one is the only
phone-visible trace of a single tap found so far. **VERIFY** which of these arrive on our firmware
with the G1 Debug screen.

## 10. Other

- `0x2C <platform>` (`01` Android): device info incl. versions; battery byte positions disagree
  between sources.
- `0x4B` notification JSON (`{"ncs_notification":…}`), left lens, chunks ≤ 176 bytes; `0x04` app
  allow-list. Not used by this app's Hebrew path (the firmware font has no Hebrew).

## Licences

| Source | Licence | Use here |
|---|---|---|
| EvenDemoApp (vendored) | BSD-2-Clause | code may be reused with notice |
| kristopherrbyrd-hue/even-g1-acess-center-1 | BSD-2-Clause (Even Realities copyright) | code may be reused with notice; do not ship its captured traffic file |
| radioegor146/even-utils | none (all rights reserved) | facts only, no code |
| JohnRThomas/even_realities_decomp | none; decompiled proprietary firmware | facts only, no code |
| ayroblu/bazel-demo | none | facts only (turn-id names) |
| JohnRThomas/EvenDemoApp wiki | none stated | facts only |
