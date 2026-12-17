---
name: g1-display
description: Rules and verified facts for drawing anything on the Even Realities G1 glasses in this repo. Use before touching G1.java, G1Transport, DisplayArbiter, any renderer (Hebrew, dashboard, navigation, captions, teleprompter, AI, chess), or any BLE command sent to the glasses.
---

# G1 display: facts and rules

The G1 firmware has no Hebrew glyphs and no RTL. Every Hebrew string shown on the glasses is laid out on the phone (bidi-correct) and sent as a 1-bit bitmap. That is the core of this project.

## Hard rules

1. All glasses output goes through `display/DisplayArbiter.kt`. Never call `displayBitmapImage()` or send display packets directly from a feature.
2. All BLE writes go through `sgcs/g1/G1Transport.kt` (one writer per lens, reply correlator). Never write a characteristic anywhere else.
3. A `0x15` BMP is a flash write on the glasses (external NOR, ~100k erase cycles per 4 KB sector, unchanged sectors are skipped). No full-screen BMP on a timer, never while the head is down, captions/teleprompter at most one frame per 1.5–2 s and only when the image changed. Keep the writes-per-hour counter working.
4. Never send a `0x15` transfer to any address other than `00 1C 00 00`. Other addresses write the firmware font/resources.
5. Clear with `0x18` only. Never send blank `0x4E` text to clear (it opens the Even AI screen and causes the "Even AI is listening" flash).
6. Anything marked VERIFY below must be proven on the glasses with logs and recorded in `docs/FIRMWARE_FACTS.md` before code depends on it.

## BMP transfer (high confidence, firmware decompilation)

- Image: 576×136, 1-bit BMP, 62-byte header, sent per lens (lenses are separate transfers; content is not relayed between them).
- Chunks: 194 payload bytes; `15 <idx>` + (chunk 0 only) `00 1C 00 00` + data. `idx` must start at 0 and increase by 1; a wrong idx gets `CA` and the counter rolls back.
- End: `20 0D 0E` → expect `20 C9`. Resets the firmware chunk counter.
- CRC: `16` + CRC-32 (same params as CRC-32/XZ = java.util.zip.CRC32) over address+image, big-endian → byte 5 must be `C9`. Resets the firmware write offset/CRC state.
- Recovery after any failure: `20 0D 0E`, then `16 00 00 00 00`, wait ~100 ms, retry once from chunk 0. Also once after connect.

## Firmware screens (screen id via `0x39`, per lens)

`0` idle · `6` dashboard · `7` bitmap · `9` teleprompter · `0x0A` navigation · `0x0B` translate · `0x10` Even AI text. Only one is active. `0x18` exits to the firmware's own screen. Right lens is master.

## Packet framing

Most multi-byte commands are `cmd, len_lo, len_hi, seq, sub, …` where len is the whole packet length as u16 little-endian (e.g. `26 06 00 <seq> …`, `0A 06 00 <seq> …`, heartbeat `25 06 00 <seq> 04 <seq>`).

## Useful commands (VERIFY each on this firmware)

- Head-up action: `08 06 00 <seq> 03 <v>` both lenses; `00` show firmware dashboard, `02` do nothing.
- Long-press action off: `26 06 00 <seq> 07 00`.
- Height/depth (native screens): `26 08 00 <seq> 02 <preview 1→0> <height 0–8> <depth 1–9>`; read back `3B`.
- Brightness: `01 <0–42> <auto 0/1>` right lens.
- Mic: `0E 01` right lens; audio arrives as LC3 on `F1`.
- Dashboard time/weather: `06 <len16> <seq> 01 …`; mode `06 … 06 <mode 0 full/1 dual/2 minimal> <pane 4 = map>`.
- Dashboard map pane image: 376×136 (dual) / 296×136 (full), plus 32×32 cursor; reference radioegor146/even-utils `ble/packets/dashboard/citywalk/*`. VERIFY whether it is stored in RAM or flash.
- Native navigation `0x0A`: `00` init, `01` trip status (turn enum, x/y u16 LE, 5 null-terminated strings: time 24B, km 24B, road 64B, turn distance 24B, speed 24B), `02` 136×136 RLE icon, `03` 488×136 raw panoramic bitmap, `04` sync every ~1 s or "Navigation service lost". Not acked; pace sends. Reference: kristopherrbyrd-hue/even-g1-acess-center-1 `docs/` and `lib/services/navigate_service.dart`.

## Input events

`F5 00` double tap (close) · `F5 20` double tap (open host feature) · `F5 02/03` head up/down · `F5 17/18` left long press/release · `F5 06/07` worn/not worn · `F5 0A <pct>` battery · `F5 0F <pct>` case battery. Single taps usually do NOT arrive as `F5 01` on 1.6.x; on the dashboard a tap may arrive as `22 08 00 00 02 <mode> <pane> <index>` (VERIFY).

## Hebrew rendering rules

- One shared renderer for every feature. No anti-aliasing, no subpixel text, pure black on white before inversion, medium or bold weight, minimum ~18 px glyph height.
- `TextDirectionHeuristics.FIRSTSTRONG_RTL` for any text containing Hebrew; wrap on the phone, never rely on the firmware to wrap.
- No scaling after rendering. Depth = horizontal disparity (each eye shifted ±d px), not size.
- Emoji become short text tokens (1-bit panel).
- Lay out inside a safe box, not the raw 576×136 edges.

## Sources

- Firmware decompilation: JohnRThomas/even_realities_decomp (`ble_process_put_req.c`, `try_to_save_file.c`, `storage_commit_thread.c`, `ui_task_handler.c`).
- HCI captures and field model: kristopherrbyrd-hue/even-g1-acess-center-1 `docs/`.
- Command tables: JohnRThomas/EvenDemoApp wiki "Even Realities G1 BLE Protocol".
- Project docs: `docs/REVIEW_2026-12.md`, `docs/PRODUCTION_PLAN.md`, `docs/STATUS.md`, `docs/FIRMWARE_FACTS.md`.
