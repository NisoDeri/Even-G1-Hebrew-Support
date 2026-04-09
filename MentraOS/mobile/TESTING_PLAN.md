# Even G1 Hebrew Support - Testing Plan

> Fill in results as you test. Use: PASS / FAIL / PARTIAL / SKIP / N/A
> Add notes on what went wrong or needs fixing.

---

## Phase 0: Build & Connectivity

| # | Test | Result | Notes |
|---|------|--------|-------|
| 0.1 | App builds with `npx expo run:android` | | |
| 0.2 | App installs and launches on phone | | |
| 0.3 | No "app entry not found" crash on launch | | |
| 0.4 | App connects to Mentra servers (no connection error) | | |
| 0.5 | Glasses discovered in scan | | |
| 0.6 | Glasses connect successfully (both L and R) | | |
| 0.7 | Battery level shows in app | | |
| 0.8 | Head-up / head-down gestures detected | | |
| 0.9 | TouchBar taps detected (single, double) | | |
| 0.10 | `clearDisplay()` clears both text AND BMP layers | | |

---

## Phase 1: Rich Hebrew Dashboard (Glasses Display)

### 1A: Dashboard Basics

| # | Test | Result | Notes |
|---|------|--------|-------|
| 1.1 | Head-up triggers our custom dashboard (NOT the stock one-liner) | | |
| 1.2 | Head-down clears the display | | |
| 1.3 | Both eyes show IDENTICAL content | | |
| 1.4 | Content is NOT cut off at top (padding fix) | | |
| 1.5 | Content is NOT cut off at bottom | | |
| 1.6 | Text is green on dark background (correct colors) | | |
| 1.7 | No "full green background" issue | | |
| 1.8 | Dashboard auto-refreshes every ~30 seconds | | |
| 1.9 | Stock MentraOS dashboard does NOT override ours | | |
| 1.10 | Changing display settings does NOT show Even dashboard | | |

### 1B: Left Column Content

| # | Test | Result | Notes |
|---|------|--------|-------|
| 1.11 | Time shows correctly (HH:MM format) | | |
| 1.12 | Date shows correctly (day, month, date) | | |
| 1.13 | Battery percentage shows | | |
| 1.14 | Next calendar event shows (if any in calendar) | | |
| 1.15 | Hebrew calendar event text renders properly | | |
| 1.16 | Now playing shows (if music is playing) | | |
| 1.17 | Divider line visible between columns | | |

### 1C: Right Column Widgets

| # | Test | Result | Notes |
|---|------|--------|-------|
| 1.18 | Weather widget shows (Kiryat Ata data) | | |
| 1.19 | Weather shows temperature and condition | | |
| 1.20 | Stocks widget shows NVDA price | | |
| 1.21 | Stocks widget shows GOOGL price | | |
| 1.22 | Stock prices have +/- change percent | | |
| 1.23 | News widget shows headlines | | |
| 1.24 | Right single tap cycles to NEXT widget | | |
| 1.25 | Left single tap cycles to PREVIOUS widget | | |
| 1.26 | Widget title visible (Weather/Stocks/News) | | |

---

## Phase 1.5: Hebrew Notifications (Glasses Display)

### Setup
- Make sure notification listener permission is granted
- Selected apps include WhatsApp, Telegram, etc.

| # | Test | Result | Notes |
|---|------|--------|-------|
| 1.5.1 | Send a Hebrew WhatsApp message → appears as BMP on glasses | | |
| 1.5.2 | Hebrew text is readable and right-to-left | | |
| 1.5.3 | App name header shows (e.g., "WhatsApp") | | |
| 1.5.4 | Send English message → displays on glasses | | |
| 1.5.5 | Mixed language (English app name + Hebrew content) works | | |
| 1.5.6 | Multiple notifications queue up | | |
| 1.5.7 | Right tap → next notification | | |
| 1.5.8 | Left tap → previous notification | | |
| 1.5.9 | Double tap → exit notification view | | |
| 1.5.10 | Notification count badge shows (if multiple) | | |
| 1.5.11 | Long Hebrew message wraps properly (doesn't overflow) | | |
| 1.5.12 | Notification text not cut off at top or bottom | | |
| 1.5.13 | Emoji in notifications render or gracefully degrade | | |

---

## Phase 2: AI Assistant

> Status: Infrastructure built, not fully wired up. Testing is limited.

| # | Test | Result | Notes |
|---|------|--------|-------|
| 2.1 | AI config screen accessible in app | | |
| 2.2 | Can select Gemini Pro model | | |
| 2.3 | Can select Groq Llama model | | |
| 2.4 | API keys loaded from .env.local (not asked) | | |
| 2.5 | Long press left TouchBar starts Even AI sequence | | |
| 2.6 | Microphone activates on phone | | |
| 2.7 | Audio captured and sent to ASR | | |
| 2.8 | LLM response displayed on glasses in Hebrew | | |

---

## Phase 3: Navigation

> Status: Infrastructure built, map display not yet implemented.

| # | Test | Result | Notes |
|---|------|--------|-------|
| 3.1 | Navigation config screen accessible in app | | |
| 3.2 | Location permission granted | | |
| 3.3 | GPS coordinates available | | |
| 3.4 | Turn-by-turn instruction shown on glasses | | |
| 3.5 | Map sketch visible on glasses | | |
| 3.6 | Head-up gesture shows map overview | | |

---

## Phase 4: Existing MentraOS Features + Hebrew

| # | Test | Result | Notes |
|---|------|--------|-------|
| 4.1 | Captions/transcription works on phone | | |
| 4.2 | Captions with Hebrew text display as BMP on glasses | | |
| 4.3 | Teleprompter accessible and works | | |
| 4.4 | Notes feature accessible | | |
| 4.5 | Translate feature accessible | | |

---

## Phase 5: Phone App UI (Even-Style Redesign)

### 5A: Home Screen

| # | Test | Result | Notes |
|---|------|--------|-------|
| 5.1 | Home screen loads without crash | | |
| 5.2 | Dark theme applied (Even-like aesthetic) | | |
| 5.3 | Glasses connection status visible | | |
| 5.4 | Battery level visible on home | | |
| 5.5 | Glasses Mirror shows what's on glasses display | | |
| 5.6 | Glasses Mirror shows Hebrew BMP correctly | | |
| 5.7 | Quick actions accessible (dashboard, notifications, etc.) | | |

### 5B: Settings Screens

| # | Test | Result | Notes |
|---|------|--------|-------|
| 5.8 | Main settings page loads ("My Even G1") | | |
| 5.9 | Device info screen loads and shows data | | |
| 5.10 | Dashboard config screen loads | | |
| 5.11 | Dashboard config: stock tickers default to NVDA, GOOGL | | |
| 5.12 | Dashboard config: weather city defaults to Kiryat Ata | | |
| 5.13 | Dashboard config: Finnhub key auto-loaded (not blank) | | |
| 5.14 | Dashboard config: can add/remove stock tickers | | |
| 5.15 | Dashboard config: can change weather city | | |
| 5.16 | AI config screen loads | | |
| 5.17 | Navigation config screen loads | | |
| 5.18 | Notification settings screen loads | | |
| 5.19 | Hebrew settings screen loads | | |
| 5.20 | Hebrew test text function works (sends BMP to glasses) | | |

### 5C: Bottom Navigation

| # | Test | Result | Notes |
|---|------|--------|-------|
| 5.21 | All tabs visible in bottom bar | | |
| 5.22 | Home tab works | | |
| 5.23 | Account tab works | | |
| 5.24 | Navigation between tabs smooth | | |

---

## Known Issues & Bugs Found

| # | Description | Severity | Phase | Status |
|---|-------------|----------|-------|--------|
| | | | | |
| | | | | |
| | | | | |

---

## Environment Info

- **Phone**: Samsung S26 Ultra
- **Android version**: 
- **Glasses**: Even Realities G1
- **Glasses firmware**: 
- **App version**: dev build
- **Date tested**: 

---

## Quick Debug Commands

```powershell
# All recent app logs
adb logcat -d --pid=$(adb shell pidof com.mentra.mentra) | Select-Object -Last 50

# Hebrew/BMP logs
adb logcat -d 2>&1 | Select-String "Hebrew|BMP|bitmap|HebrewNotif" | Select-Object -Last 30

# Display sends
adb logcat -d 2>&1 | Select-String "sendTextWall|displayBitmap|clearDisplay|text_wall|dashboard" | Select-Object -Last 20

# Phone screenshot
adb exec-out screencap -p > phone_screenshot.png

# Force restart app
adb shell am force-stop com.mentra.mentra; Start-Sleep 3; adb shell am start -n com.mentra.mentra/.MainActivity

# Rebuild and install
npx expo run:android
```
