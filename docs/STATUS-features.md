# Feature libraries status (branch `features/core-libs`)

Pure Kotlin feature logic under `modules/core/android/src/main/java/com/mentra/core/featurelib/`.
These modules contain no bitmaps, BLE or Android UI. Each one produces a model and `lines()`, and the shared
Hebrew renderer will draw them later. Integration notes are in `docs/FEATURES-INTEGRATION.md`.

Worktree: `C:\g1\g1-features` (separate from `C:\g1\g1-ui`, which stays on `ui/redesign`).
It has its own `node_modules` and a copy of `android/` so `:core:testDebugUnitTest` runs here.

Test command (from `MentraOS/mobile/android`):
`./gradlew :core:testDebugUnitTest -PreactNativeArchitectures=arm64-v8a`

## Progress

| # | Task | Status | Tests |
|---|---|---|---|
| 1 | Voice actions (`voice`, `text`, `lists`) | done | 29 new; `:core` 55/55 pass |
| 2 | TOTP (`totp`) | done | 15 new; `:core` 70/70 pass |
| 3 | Timers + Pomodoro (`timers`) | done | 12 new; `:core` 82/82 pass |
| 4 | Hebrew date, Shabbat, holidays | | |
| 5 | Morning brief + RSS | | |
| 6 | Captions text logic | | |
| 7 | Guitar mode | | |
| 8 | Chess | | |
| 9 | Notification reply | | |
| 10 | Flashcards (FSRS) | | |

## 1. Voice actions

- `Action` / `ParamSpec` / `ActionParams` / `ActionResult`, `ActionRegistry` (validates required
  params; `toJsonSchema()` exports function declarations: name, description, JSON-schema parameters,
  Hebrew left unescaped).
- `IntentParser` with `IntentRule`s (`DefaultIntentRules`): start/stop/pause/resume timer,
  start_pomodoro, show_code, list_accounts, add_to_list, when_is_shabbat, reply_to_last.
  Features can add rules with `withRules()`.
- `NumberWords` (Hebrew and English number words, digits, Hebrew prefixes ו/ל/ב/ה) and `DurationParser`
  ("רבע שעה", "שעה וחצי", "שעתיים", "half an hour", "1 hour 10 minutes").
- `text.TextFit`: `DisplaySpec(maxCharsPerLine = 22, maxLines = 3)`, wrap/truncate/paginate/clock.
- `lists.ListStore`: in-memory named lists + `add_to_list` action (so "תוסיף לרשימה חלב" works end to end).
- Tests: 66 utterances (36 Hebrew, 30 English), including ones that must not match.

Open questions:
- show_code returns the account as spoken ("גיטהאב", "לאמזון"); the TOTP module matches it against
  account names and aliases, with Hebrew transliterations and an optional prefix letter.
- reply_to_last strips the Hebrew "that" prefix ("שאני" → "אני") using a keep-list of words that really
  start with ש. Real dictation samples would improve it.

## 2. TOTP (2FA codes)

- `Totp` (HOTP RFC 4226 + TOTP RFC 6238; SHA1/256/512; 6–8 digits; any period), `Base32`.
- `OtpAuthUri.parse/build` for `otpauth://totp/...` (QR content). It rejects hotp, bad base32,
  unknown algorithms, digits other than 6–8 and a bad period.
- `SecretStore` interface + `InMemorySecretStore`. `totp/device/KeystoreSecretStore` (device only, no
  tests) uses an AES-256-GCM key in the Android Keystore and keeps the ciphertext in private SharedPreferences.
- `TotpService`: accounts (metadata JSON export without secrets), `code()` with an injected clock,
  `find()` with fuzzy spoken names (`AccountMatcher`: Hebrew transliterations of ~45 services,
  prefix letters, Levenshtein for typos, user aliases), `lines()` = name / "287 082" / "עוד N שניות".
- Actions: `show_code(account)`, `list_accounts`.
- Tests: all RFC 6238 Appendix B vectors (3 algorithms × 6 times), RFC 4226 vectors, URI cases,
  matching, voice end to end.

Open questions:
- Redraw policy: draw once on request and again only when the code rolls over. The "N seconds" line
  is a snapshot, not a countdown, so there are no per-second frames. Should the screen auto-hide
  after ~10 s?
- Importing from Google Authenticator export QR (`otpauth-migration://`, protobuf) is not done yet.

## 3. Timers and Pomodoro

- `text.Clock` / `ManualClock` (injected time, shared by all modules).
- `TimerEngine`: several named timers (same name replaces the old one), pause/resume (exact, based on
  the remaining time), stop by name (tolerates Hebrew prefixes) or the one ending soonest, stop all.
- Pomodoro (`PomodoroConfig` 25/5/15, long break after 4): phases follow on automatically and are timed
  from the previous phase's end, so a late poll catches up exactly. Pause/resume.
- No ticking inside. The integration calls `poll()` at `nextDeadlineMs()` (one alarm) and gets
  `TimerEvent.Finished` / `PomodoroPhaseStarted`. `version` changes only on state changes, never because time passed.
- `lines()`: finished first ("ביצים: נגמר!"), then the Pomodoro ("פומודורו 2 עבודה 23:00"), then timers
  soonest first ("טיימר פסטה 03:12", "|| " suffix when paused). The time always fits; the name is
  shortened instead.
- Actions: `start_timer(minutes, name)`, `stop_timer(name, all)`, `pause_timer`, `resume_timer`,
  `start_pomodoro(work_minutes)`. "stop pomodoro" goes through `stop_timer(name="pomodoro")`.

Open questions:
- Timer alarms need a foreground service/AlarmManager wake-up to fire with the phone asleep. That
  belongs to the wiring step.
- Paused marker is ASCII `||` (the 1-bit renderer may lack a pause glyph).
