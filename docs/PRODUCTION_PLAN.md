# Even G1 Hebrew — production plan (zero-cost)

Dec 17, 2026 · @Nissim Deri

## Summary

Everything in this plan runs on the phone or uses free, keyless services: no paid API, no subscription, no extra hardware. Live Hebrew captions run on-device with an ivrit.ai-trained Whisper model; the assistant runs Gemma on-device through Google’s LiteRT-LM; chess reuses the MIT-licensed EvenChess logic; input uses the G1’s own taps and the phone.

Scope, in priority order:

1. Live Hebrew captions of the person talking to you.
2. Hebrew notifications from any app.
3. Dashboard (time, weather, calendar, next notification) in Hebrew.
4. Height and depth control that actually moves what you see.
5. Production-quality phone app UI, Hebrew-first, matching the Even app’s polish.
6. Local AI assistant.
7. Chess on the glasses.

This plan builds on the review doc (“Even G1 Hebrew Support — code review & roadmap”); its phases 0–2 (transport rewrite, `DisplayArbiter`, flash budget) are prerequisites for everything here and are not repeated.

“Production” here means: a stranger can install the APK, pair, and use every feature without ADB or editing code; nothing crashes over a full day; the glasses never show a frame from the wrong feature; and every screen of the app looks deliberate in Hebrew and English.

## Decisions that override the rest of this plan

These came after the plan was written and win wherever a section says otherwise.

1. **One user, one phone.** The app serves only its owner on a Samsung Galaxy S26 Ultra. Drop device tiers, model fallbacks for weak phones, onboarding for strangers, GitHub releases and accessibility-for-others items; pick the best model that runs well on the S26 Ultra (ivrit.ai turbo for STT, Gemma 4 E2B on GPU for AI).
2. **Hebrew is a glasses problem, not an app problem.** The G1 firmware has no Hebrew glyphs and no RTL, so every Hebrew string the glasses show is rendered on the phone (bidi-correct) into a bitmap. That is the core of the project.
3. **The app UI defaults to English,** with Hebrew as a language option in Settings (strings in resources, switchable at runtime, RTL layout only when Hebrew is chosen).
4. **Two UI branches in parallel.** `ui/redesign` builds the Design mockups; `ui/current` polishes the existing Even-like UI. Both branch from `main` and touch only `MentraOS/mobile/src/` (screens, theme, navigation). All native work (glasses transport, arbiter, renderers, features) lands on `main` first and is merged into both branches. Use two git worktrees so two Claude Code sessions can run at once. At the end, cherry-pick the best screens into one branch.
5. **Shared memory between this chat and Claude Code** is the public GitHub repo: Claude Code keeps `docs/STATUS.md` current (what changed, what was tested, open questions, logs) and commits it; the chat reads the repo before planning.

## Zero-cost stack

Every component below is free, open, and runs on the phone; the only cost is a one-time model download over Wi-Fi.

| Need | Choice | Size | Licence | Notes |
| --- | --- | --- | --- | --- |
| Hebrew STT, accurate | [ivrit-ai/whisper-large-v3-turbo](https://huggingface.co/ivrit-ai/whisper-large-v3-turbo) via whisper.cpp, q5\_0 ([Ozen’s Android build](https://github.com/arbelonson-source/ozen-models/releases)) | 574 MB | Apache-2.0 | About 10.6% WER on WhatsApp voice notes; heavy, best on recent Samsung/Pixel |
| Hebrew STT, light | [whistle-he](https://huggingface.co/MaorB/whistle-he) (55 M params) via ONNX Runtime | 25 MB (Cactus) / 396 MB (ONNX) | Apache-2.0 (ivrit.ai data licence) | 8.8–18.8% WER; fast enough for low-end phones |
| STT fallback, online | Android `SpeechRecognizer` with `he-IL` | 0 | System | Free, no key; needs network; restarts every few seconds, so treat as fallback |
| On-device LLM | Gemma 4 E2B (or Gemma 3n E2B) through [LiteRT-LM Kotlin API](https://developers.google.com/edge/litert-lm/overview) | \~2–3 GB | Gemma terms | Google reports 52 tokens/s decode on GPU on a Samsung S26 Ultra; MediaPipe LLM Inference is now maintenance-only |
| LLM fallback, small phones | Gemma 3 1B (4-bit) | \~0.5 GB | Gemma terms | Weaker Hebrew; short answers only |
| VAD | Silero VAD (already in `stt/VadGateSpeechPolicy.kt`) | \~2 MB | MIT | Gates STT so it only runs on speech |
| Chess | [EvenChess](https://github.com/dmyster145/EvenChess) logic: chess.js + stockfish.js | \~2 MB | MIT app; Stockfish is GPL-3 | Shipping Stockfish makes the distributed app GPL-3; acceptable for an open-source app |
| Weather | Open-Meteo (keyless, already used by `WeatherProvider`) | 0 | Free for non-commercial use | No key |
| Calendar, notifications | Android `CalendarContract`, `NotificationListenerService` | 0 | System | Already in the code |
| Input | G1 taps and long-presses, phone UI, phone volume keys while the app is foreground | 0 | n/a | Replaces the remote and ring |

Two rules follow from this table. First, models are downloaded on first use from inside the app with a progress bar and checksum, never bundled in the APK. Second, every AI or STT feature declares a minimum device tier and degrades to the lighter model rather than failing.

## Live Hebrew captions

Captions should appear on the glasses within about 2.5 s of the other person speaking, as two or three stable Hebrew lines, entirely offline. The pipeline is audio → VAD → sliding-window Whisper → text stabiliser → caption layout → `DisplayArbiter`.

**Audio source.** Offer both and default to the phone:

- Phone mic (default): placed on the table or held toward the speaker, it hears the other person better than the wearer.
- G1 mic: enable with `0x0E 01` on the right side; audio arrives as LC3 frames on `0xF1`, which MentraOS already decodes (`utils/audio/Lc3Player.java`). It sits near the wearer’s mouth, so it mostly captures the wearer.

**Recognition.** Whisper is not a streaming model, so run it on a rolling window:

- VAD (Silero) opens a segment on speech and closes it after \~600 ms of silence.
- While a segment is open, re-transcribe the last 4–6 s every \~1 s on a background thread.
- Stabilise with the “local agreement” rule from whisper\_streaming: words that two consecutive passes agree on become committed and never change; only the tail stays tentative.
- Model tier: ivrit.ai turbo q5\_0 on capable phones, whistle-he otherwise; choose automatically from a 10 s benchmark on first run, overridable in settings.

**Display.** The firmware font has no Hebrew, so captions are BMP frames, which makes the flash budget matter (review F2):

- Two lines at about 28 px, right-aligned, newest at the bottom; committed text keeps its exact pixels so most flash sectors stay unchanged between frames.
- At most one frame every 1.5–2 s, only when committed text changed; tentative words appear in the next frame, not as their own frame.
- Long silence (> 8 s) clears the display with `0x18`.

**Phone side.** A full transcript screen with timestamps, search, copy and share; sessions saved locally; optional “summarise this conversation” with the local LLM.

**Acceptance criteria.**

- [ ] 10 minutes of two-person Hebrew conversation, phone mic at 1 m, network off: no crash, median speech-to-glasses latency ≤ 2.5 s (log timestamps at VAD start and at `C9` for the frame).
- [ ] Committed words never change on screen once shown.
- [ ] Flash frames per minute ≤ 40 during continuous speech (counter from review phase 2).
- [ ] Battery drain per hour of captions measured and shown in the debug screen; target recorded in `docs/FIRMWARE_FACTS.md` after the first test.

## Hebrew notifications and dashboard

Notifications become a short overlay owned by the arbiter: they interrupt the dashboard, queue behind navigation and captions, and return the screen to its previous owner when done. The dashboard moves to the firmware’s native screen with a Hebrew pane, so head-up is instant and costs no full-screen flash write.

### Notifications

- Source: the existing `NotificationListener`. Ignore ongoing, progress, media-style and group-summary notifications; deduplicate by notification key plus a hash of title and text (WhatsApp re-posts the same message several times).
- Per-app allowlist in the phone app, with icons, defaulting to messaging apps (WhatsApp, Telegram, SMS, Signal, Gmail, calls).
- Rendering: app name and sender on one line, message below, right-aligned, bidi-correct for mixed Hebrew/English/emoji (emoji replaced by a short text token, since the panel is 1-bit). Long messages get pages.
- Behaviour: show for 6 s (configurable), then return to the previous owner. While captions are active, show only a one-line banner at the top of the next caption frame instead of taking the screen.
- Controls, matching the official G1 mapping: on a notification, tap = next notification or page; double tap = dismiss. Verify on the device which taps arrive (review F8).
- Quiet hours and “follow phone Do Not Disturb”.

### Dashboard

Recommended model (pending your decision in the review doc): the firmware’s own dashboard draws time, date, weather, battery and notification count; the app pushes time and weather with `0x06` and fills the right-hand pane with a Hebrew image (376×136 in dual mode) using the map-pane packets from radioegor146/even-utils.

Pane content, cycled on head-up or by a tap, each rendered as one image:

1. Next calendar event with time and location.
2. Last unread notification (sender and first line).
3. Hebrew date, using ICU’s `HebrewCalendar` (built into Android, free), plus Shabbat and holiday times computed on the phone (for example with the KosherJava zmanim library) so no network is needed.
4. Weather detail for the next hours from Open-Meteo.
5. Now playing (title, artist).

Rules: render the pane only when its data changed; never on a timer while the head is down. If the native dashboard turns out not to accept the pane on your firmware, fall back to the BMP dashboard rendered on head-up from cached data only.

**Acceptance criteria.**

- [ ] Head-up shows the dashboard in under 1 s, with a Hebrew pane, 50 times in a row.
- [ ] A WhatsApp message in Hebrew appears on the glasses within 2 s, once, correctly ordered, and the dashboard or captions return afterwards.
- [ ] An idle hour with the head mostly down produces zero `0x15` writes.

## Display height and depth control

Height and depth must work identically for native firmware screens and for our BMP frames. Native screens use the firmware command; BMP frames get the same effect by shifting pixels, applied once in the transport layer so no renderer has to know about it.

**Native screens (dashboard, navigation, firmware text).** Send `26 08 00 <seq> 02 <preview> <height 0–8> <depth 1–9>`: first with preview = 1 while the user drags the slider (the glasses stay lit), then preview = 0 to commit. Read back with `0x3B`. This is how the official app’s height setting works.

**BMP frames: height.** First test whether the firmware applies its raster height to the bitmap screen (the decompiled `ui_raster_height_task` recomputes a canvas origin; it may or may not affect screen id `7`). If it does not, emulate it: shift the whole frame vertically by `offsetY = (height − 4) × k` pixels, with `k` (≈ 6 px) tuned so a BMP and the native dashboard sit at the same height at every setting.

**BMP frames: depth.** Perceived depth on a binocular display comes from horizontal disparity between the eyes, not from size. Left and right already receive separate transfers, so send each eye the same frame shifted horizontally in opposite directions by `d = (depth − 5) × j` pixels (start with `j` ≈ 2 px; find the sign that makes higher depth look farther). Delete `applyDepthScale()` in both renderers.

**Where it lives.** A single `DisplayGeometry` object (height, depth, calibration constants) read by the transport just before chunking: it produces a left frame and a right frame from the one frame a feature submitted. CRC is computed per side. Flash wear does not increase, since each lens writes only its own image.

**Calibration screen in the app.** Shows a test pattern on the glasses (native and BMP side by side, toggled every 2 s) with height and depth sliders, a live preview of the frame on the phone, and “Reset to default”. Changes apply within 300 ms while dragging, commit on release.

**Acceptance criteria.**

- [ ] Moving height from 0 to 8 visibly moves both native and BMP content, by the same amount.
- [ ] Moving depth from 1 to 9 makes BMP text appear nearer/farther without changing its size, confirmed by you on the glasses.
- [ ] Settings survive app restart and glasses reconnect.

## Local AI assistant

Yes, a local model works in an Android app: Google’s LiteRT-LM has a stable Kotlin API and runs Gemma 4 E2B and Gemma 3n on recent phones fully offline. Replace the Groq client (which needs a key) with a local implementation of the existing `ai/LLMClient.kt` interface.

**Flow.** Hold left TouchBar (`F5 17`) → record from the G1 mic → Hebrew STT (same engine as captions, non-streaming) → release (`F5 18`) → Gemma with a Hebrew system prompt → answer paginated into frames → double tap to page or exit. Keep the last 6 turns as context so follow-ups work, cleared after 2 minutes of inactivity.

**Model handling.**

- `LocalGemmaClient` on LiteRT-LM (not MediaPipe LLM Inference, which is now maintenance-only).
- Download on demand from the in-app model manager with size, checksum and Wi-Fi-only default.
- Device tier: Gemma 4 E2B (or 3n E2B) on phones with ≥ 8 GB RAM using the GPU backend; Gemma 3 1B otherwise.
- Load lazily on first question, keep warm for 5 minutes, then unload to free memory.
- If the phone offers Gemini Nano through Android AICore / ML Kit GenAI, offer it as an alternative backend; it is free and system-managed but available only on some devices.

**Glasses-shaped answers.** System prompt: answer in the user’s language, at most 3 short sentences, no lists or markdown, numbers as digits. Cap generation at \~120 tokens. Stream tokens into a buffer and show the first page as soon as it is full instead of waiting for the end.

**Useful local tools (function calling).** Gemma 4 supports function calling through LiteRT-LM. Start with four tools: current time/date, next calendar events, add a to-do (feeds the QuickList-style list), and “what did they just say” (the last 2 minutes of the caption transcript). The last one turns captions plus AI into a free Conversate-lite.

**Hebrew quality check.** Before shipping, run a fixed set of 30 Hebrew prompts (facts, conversions, short advice, summarising a caption transcript) on each model tier and keep the outputs in `docs/ai-eval/`; pick defaults from that, not from benchmarks.

**Acceptance criteria.**

- [ ] With network off, a spoken Hebrew question gets its first answer page on the glasses within 6 s on your phone.
- [ ] A follow-up question that depends on the previous answer is answered correctly.
- [ ] The app’s memory returns to its pre-AI level within 6 minutes of the last question.

## Chess on the glasses

Build chess natively in Kotlin rather than embedding the G2 web app: the G1 has no scroll gesture and a canvas half the height, so EvenChess’s UI does not transfer, but its MIT-licensed logic and content do.

**What to reuse from [EvenChess](https://github.com/dmyster145/EvenChess) (MIT):** the voice-move grammar (“knight to c3”, “e takes d5”, “castle king side”, NATO letters, promotion), the difficulty presets mapped to Stockfish levels 0–9, Bullet Blitz time controls (1+0 … 5+5), and the Academy drills (coordinates, tactics, checkmate, knight path, famous-game PGN study). Port the logic, credit it in `THIRD_PARTY.md`.

**Engine and rules.** A Kotlin/Java chess library for move generation and legality (for example `bhlangonijr/chesslib`, Apache-2.0) plus Stockfish over UCI as a bundled arm64 binary. Stockfish is GPL-3, which is fine for an open-source app but means the distributed APK is GPL-3; note it in the README.

**Glasses layout (576×136, one frame per move).**

- Left: the board at 136×136 (17 px squares), with hand-drawn 1-bit piece sprites of about 13 px, light squares as a dotted pattern so pieces stay readable, last move outlined.
- Right: whose turn, the last 6 moves in algebraic notation, a short Hebrew status line ("שח", "תורך", "המחשב חושב…"), and clocks in blitz mode.
- Board pixels stay put between frames, so most flash sectors are unchanged per move.

**Input (no extra hardware).**

- Phone: a full interactive board in the app, the primary input.
- Voice: hold left TouchBar, say the move in English or Hebrew piece names (מלך, מלכה, צריח, רץ, פרש/סוס, רגלי + square), confirm with a tap or cancel with double tap. Recognition reuses the captions STT with a constrained grammar.
- Glasses taps: double tap opens a small menu (resign, undo, new game) where the firmware delivers the event.

**Acceptance criteria.**

- [ ] A full game against level 3 played by voice only, without touching the phone, with no illegal move accepted.
- [ ] Engine reply shown on the glasses within 2 s at levels 0–5.
- [ ] Game state survives app restart.

## App UI: comparison and design direction

The target is the Even app’s restraint (dark, monochrome, a live mirror of the glasses at the top, square tiles) rebuilt Hebrew-first, with the MentraOS cloud, store and account screens removed from the user’s path. Reference: the 40 screenshots in `even app screenshots/` in the repo.

| Aspect | Even app (G1) | MentraOS app | This app today | Target |
| --- | --- | --- | --- | --- |
| First screen | Live dashboard mirror, battery, 2-column feature tiles | Installed “apps” list, cloud status | Even-like restyle over Mentra structure | Mirror + status strip + feature tiles |
| Navigation | Home → feature page; settings via “My Even G1” | Tabs: home, store, account | Mixed tabs and mini-apps | Home, Transcript, Settings tabs only |
| Visual language | Charcoal background, grey cards, thin line icons, pale-yellow selection, segmented controls | Brighter, card-heavy | Close to Even, inconsistent across screens | One token set used everywhere |
| Language | English (Hebrew place names only) | English | Partial Hebrew | Hebrew default, full RTL mirroring, English option |
| Settings depth | Grouped rows with chevrons: Device info, HeadUp, TouchBar, Voice | Many technical toggles | Many debug-level options exposed | Simple rows; debug behind 7 taps on version |
| Feature pages | Teleprompt files, QuickNote folders, Navigate map with travel modes | Per-app webviews | Partly built screens | Captions, Notifications, Dashboard, AI, Chess, Navigate |
| Onboarding | Case-open pairing illustration, “Searching / Connecting” | Account login first | Inherited Mentra login | No login; pair, permissions, model download, done |

**Design principles.**

1. Hebrew first: `I18nManager.forceRTL` when the locale is Hebrew; mirror chevrons, sliders and tile order; numbers and Latin stay LTR inside RTL text.
2. One type family with real Hebrew design: Heebo or Rubik for UI (both free, OFL), tabular digits for clocks and battery.
3. Tokens, not ad-hoc colours: background `#151515`, surface `#222222`, raised `#2B2B2B`, text `#EDEDED` / `#9A9A9A`, accent pale yellow `#E9E4A6` for selection only, green `#7CFFB2` reserved for anything that mirrors the glasses display.
4. The mirror is the hero: every feature page shows what the glasses show right now, from the same frame the transport sent.
5. No account, no cloud: remove MentraOS login, store and cloud apps from navigation (keep the code until a later cleanup).
6. Every async action shows state: connecting, downloading model (percent and size), glasses busy.

Mockups of five phone screens (home, live captions, display position, notifications, chess) and the four glasses frames at 2× are in [G1 Hebrew — app UI](https://claude.ai/artifact/GwrWJCCTDkTsWMWLXJPf4z). Claude Code should treat them as the visual spec; the glasses-frames board also fixes font sizes and update rules per frame.

## Production readiness checklist

The app is production-ready when every box below is ticked on a clean phone that has never had ADB or a dev build.

**Reliability**

- [ ] Foreground service keeps BLE alive with the screen off for 8 hours; reconnects automatically within 10 s after the glasses leave and return to range or come out of the case.
- [ ] No ANR or crash in a full day of mixed use; crashes captured locally (no paid service) to a file the user can share from Settings.
- [ ] Battery optimisation exemption requested with an explanation screen.

**Display correctness**

- [ ] All output through `DisplayArbiter`; an automated test feeds simultaneous requests from every feature and asserts the priority order.
- [ ] Flash-writes-per-hour counter visible in debug; idle hour = 0.
- [ ] Both lenses always show the same content (except the deliberate depth shift).

**First run**

- [ ] No login. Steps: language → pair (case open) → permissions (notifications, mic, location optional, calendar optional) with a reason for each → model download (Wi-Fi, size shown) → short glasses tutorial.
- [ ] Every permission can be declined and the related feature shows how to enable it later.

**Privacy**

- [ ] Audio and transcripts never leave the phone; stated on the captions screen.
- [ ] Network calls limited to model downloads, Open-Meteo, and the optional STT fallback, all listed in Settings → Privacy.

**Quality bar**

- [ ] Unit tests for the BMP builder, bidi layout, RLE encoder, chunker, CRC and notification dedupe; CI on GitHub Actions (free for public repos) runs them and builds a release APK.
- [ ] Signed release APK published on GitHub Releases with a changelog; version shown in the app.
- [ ] Hebrew and English strings in resource files, no hard-coded UI text.
- [ ] Accessibility: TalkBack labels on all controls, minimum 48 dp touch targets, text scales to 130% without clipping.

## Milestones and order of work

Eight milestones in a straight run; each ends with an on-glasses test that you run and a log Claude Code reads before moving on.

1. **M0 — Stable core** (review phases 0–2): transport rewrite, `DisplayArbiter`, flash counter. Gate: review phase 2 gate.
2. **M1 — Height and depth** (`DisplayGeometry`, calibration screen). Done early because every later frame depends on it. Gate: section “Display height and depth control”.
3. **M2 — Notifications in Hebrew.** Gate: section “Hebrew notifications and dashboard”, notification criteria.
4. **M3 — Dashboard** (native + Hebrew pane, or BMP fallback). Gate: dashboard criteria.
5. **M4 — Live captions** (model manager, VAD, sliding-window Whisper, stabiliser, caption layout, transcript screen). Gate: captions criteria.
6. **M5 — App UI rebuild** to the Design mockups: tokens, RTL, new navigation, onboarding without login. Can run in parallel with M2–M4 if you prefer, since it touches only `src/`.
7. **M6 — Local AI** on LiteRT-LM with the four local tools. Gate: AI criteria.
8. **M7 — Chess.** Gate: chess criteria.

Then the production checklist as a release candidate, and a v1.0 GitHub release.

## Prompt to paste into Claude Code

Export this doc as Markdown to `docs/PRODUCTION_PLAN.md` (next to `docs/REVIEW_2026-12.md`), save the Design mockups’ exported images or PDF to `docs/design/`, then paste:

```markdown
Context: Even G1 Hebrew Support (MentraOS fork). Read, in this order:
1. docs/REVIEW_2026-12.md  (bugs, firmware facts, review phases 0-2)
2. docs/PRODUCTION_PLAN.md (features, zero-cost stack, milestones M0-M7, acceptance criteria)
3. docs/design/            (visual spec for the phone app)

Hard constraints:
- Zero cost: no paid APIs, no API keys required for any default feature, no extra hardware.
  Remove the Groq client from default paths; AI runs on-device via LiteRT-LM (Kotlin API).
- Offline-first: captions and AI must work with network off. Models are downloaded in-app
  (Wi-Fi default, checksum, progress), never bundled in the APK.
- Every glasses frame goes through DisplayArbiter -> DisplayGeometry -> transport.
  No feature calls displayBitmapImage() directly.
- Flash budget: no full-screen BMP on a timer while the head is down; captions <= 1 frame per 1.5-2 s;
  keep the writes-per-hour counter working.
- Licences: record every third-party component in THIRD_PARTY.md. Stockfish is GPL-3 (acceptable, note it).
  Port EvenChess logic (MIT) with credit; do not copy AGPL code (Gadgetbridge).
- Hebrew first: RTL layout, Heebo or Rubik, strings in resources (he + en).

Way of working:
- One milestone at a time, M0 first. Within a milestone: short plan -> implement -> unit tests -> tell me the
  exact on-glasses test to run (from the plan's acceptance criteria) -> wait for my logcat -> fix -> next.
- Before relying on any protocol detail marked "verify", prove it with logs and record it in docs/FIRMWARE_FACTS.md.
- Keep commits small, one concern each, message explains why and cites the source file/doc you relied on.
- Never delete MentraOS code wholesale; hide unused screens (store, login, cloud apps) from navigation first.
- If something in the plan is wrong once tested, say so, propose the change, update the plan doc section.

Start: summarise in 10 lines what M0 changes, list the files you will touch, then begin.
```

## Sources

- [LiteRT-LM overview (Google AI Edge)](https://developers.google.com/edge/litert-lm/overview)
- [Blazing fast on-device GenAI with LiteRT-LM (Google Developers Blog, May 2026)](https://developers.googleblog.com/en/blazing-fast-on-device-genai-with-litert-lm/)
- [MediaPipe LLM Inference guide for Android (maintenance-only notice)](https://developers.google.com/edge/mediapipe/solutions/genai/llm_inference/android?authuser=7)
- [ivrit-ai/whisper-large-v3-turbo](https://huggingface.co/ivrit-ai/whisper-large-v3-turbo)
- [Ozen models: Hebrew Whisper for Android (whisper.cpp q5\_0)](https://github.com/arbelonson-source/ozen-models/releases)
- [whistle-he: small Hebrew STT model](https://huggingface.co/MaorB/whistle-he)
- [EvenChess (MIT), chess for Even G2](https://github.com/dmyster145/EvenChess)
- [radioegor146/even-utils: dashboard map-pane images](https://github.com/radioegor146/even-utils)
- Even app screenshots: `even app screenshots/` in the project repo
