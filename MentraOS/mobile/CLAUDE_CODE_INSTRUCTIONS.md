# How to Run Claude Code on This Project

## Step 1: Open Terminal (Outside Cursor)

Open Windows Terminal or PowerShell.

## Step 2: Navigate to Project

```powershell
cd C:\Users\nissi\Desktop\Glasses\MentraOS\mobile
```

## Step 3: Launch Claude Code

If you have Claude Code installed:
```powershell
claude
```

If not installed yet:
```powershell
npm install -g @anthropic-ai/claude-code
claude
```

You may need to authenticate with your Anthropic API key on first launch.

## Step 4: Paste the Mega-Prompt Below

Copy everything between the `---START PROMPT---` and `---END PROMPT---` markers and paste it into Claude Code.

---START PROMPT---

Read the following files FIRST before doing anything:
- claude.md (project guide — architecture, build commands, coding conventions)
- prd.md (product requirements — what features should exist)
- plan.md (implementation plan — how to build each feature)
- todo.md (680-item task list — your work queue)

RULES:
1. You are working on a React Native / Expo app for Even Realities G1 smart glasses.
2. This is a Windows machine using PowerShell. Use ";" not "&&" to chain commands.
3. Work through todo.md systematically. Start with SECTION B (critical bugs), then C through AE.
4. When you complete a task, update todo.md: change "[ ]" to "[x]" for that item. NEVER delete items.
5. After every ~20 completed items, do a native build to catch compile errors: cd android; .\gradlew.bat assembleDebug
6. Do NOT run the app on the phone or test with glasses — I will do that. Focus on writing correct code.
7. For new React Native screens: create the .tsx file, add proper Expo Router file-based routing, use the dark theme (background #1C1C1E, text white, accent #007AFF), and add all the UI elements described in the todo.
8. For new CoreModule methods: add AsyncFunction in CoreModule.kt AND type declaration in modules/core/src/CoreModule.ts (the "declare class CoreModule" block) AND the types in Core.types.ts if it's an event.
9. Never use emojis in text that renders to 1-bit BMP (576x136 monochrome). Use Canvas-drawn shapes instead.
10. Use "sans-serif-medium" for bold text, "sans-serif" for body text in BMP rendering.
11. GlassesStore values from JS are always Double — cast with (as? Number)?.toInt(), never (as? Int).
12. Log with Bridge.log("TAG: message") in Kotlin/Java code.
13. Settings keys: "dashboard_xxx" for dashboard, "hebrew_xxx" for notifications, "ai_xxx" for AI.
14. All BMP content is 576x136 pixels, 1-bit (black and white only). Never change this.
15. Do NOT modify G1.java unless absolutely necessary (it's the BLE core and very fragile).
16. Do NOT add any paid API dependencies. All APIs must be free tier / zero cost.
17. When creating new screens, always handle the iOS case (show a message like "This feature requires Android with Even Realities G1 glasses" using Platform.OS check).
18. Keep working until you've completed at least 100 items or run out of context. Don't stop early.

PRIORITY ORDER:
- First: Fix all dead buttons and broken screens (Section B)
- Second: Build new React Native screens for Translate, QuickNote, Teleprompter, Transcribe (Sections D, E, F, G) — these tiles on the home screen currently show blank/fallback
- Third: Wire all new screens to CoreModule (add AsyncFunctions)
- Fourth: Navigation screen rewrite (Section C)
- Fifth: AI config fixes (Section H)
- Sixth: Dashboard improvements (Section I)
- Seventh: Notification improvements (Section J)
- Eighth: Home screen fixes (Section K)
- Ninth: Settings & UI fixes (Section L)
- Tenth: All remaining sections

START NOW. Read the 4 documentation files, then begin with Section B item B001.

---END PROMPT---

## What to Expect

Claude Code will:
1. Read your project docs
2. Start fixing bugs (Section B)
3. Create new React Native screens for broken features
4. Add native Kotlin methods to CoreModule
5. Build periodically to catch compile errors
6. Mark completed items in todo.md with [x]

It should run for 30-60+ minutes from a single prompt. When it finishes or pauses, paste:

```
Continue working through todo.md. Pick up where you left off. Keep marking items [x] when done.
```

## After Claude Code Finishes

1. Build: `cd android; .\gradlew.bat assembleDebug`
2. Install: `adb -s R5GL24C51BK install -r android\app\build\outputs\apk\debug\app-debug.apk`
3. Forward port: `adb -s R5GL24C51BK reverse tcp:8081 tcp:8081`
4. Start Metro: `npx expo start --port 8081 --clear`
5. Test on phone + glasses
6. Come back to Cursor and tell me what works and what doesn't
