# Handoff: read the docs, not this file

This file used to hold a long debugging handoff. Several of its claims were wrong (see
`docs/REVIEW_2026-12.md`, section "Corrections to HANDOFF_PROMPT.md"), so it is now only a pointer.

Read, in this order:

1. `docs/STATUS.md`: current state, what was tested, open questions. Updated after every step.
2. `docs/PRODUCTION_PLAN.md`: goals, milestones M0–M7 and acceptance criteria. Its section
   "Decisions that override the rest of this plan" wins over everything else.
3. `docs/REVIEW_2026-12.md`: root causes of the old bugs and the phased plan (phases 0–2 = M0).
4. `.claude/skills/g1-display/SKILL.md`: hard rules for anything shown on the glasses.
5. `docs/FIRMWARE_FACTS.md`: protocol facts proven on our glasses (firmware version noted).
6. `docs/research/G1_PROTOCOL_NOTES.md`: byte-level protocol notes with sources.

Rules that replace the old model:

- The G1 has one active firmware screen at a time (dashboard, bitmap, Even AI text, navigation …),
  not two independent layers. `0x18` leaves the current screen.
- Every glasses frame goes through `display/DisplayArbiter.kt`; every BLE write through
  `sgcs/g1/G1Transport.kt`. Never call `displayBitmapImage()` from a feature.
- Each `0x15` BMP is a flash write: no full-screen BMP on a timer or with the head down.
- Debug from bytes: Developer Settings → G1 Debug (raw TX/RX per lens, F5 events, `0x39` screen id,
  BMP results, flash writes per hour), or logcat tag `G1RAW` with the raw-log toggle on.

Build and device commands are in `MentraOS/mobile/CLAUDE.md`. Machine-specific notes (device
serials, local paths) belong in an untracked `LOCAL.md`, not in this public repo.
