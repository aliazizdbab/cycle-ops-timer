# Cycle Ops Timer

A production-ready, native Android (**Kotlin + Jetpack Compose**) sequential interval timer engineered for industrial and field operations (pre-loaded with **Pipe Operations**: `Work | Pipe Up and Down` 30:00 → `Hold Pipe` 05:00, Infinite Loop).

## Key Features
- **Sequential Multi-Phase Execution:** Automatic phase-to-phase transitions with zero cumulative drift (`SystemClock.elapsedRealtime()`).
- **Full Preset Flexibility:** Create, edit, duplicate, reorder, and delete unlimited local presets with 2+ custom phases (`HH:MM:SS`, name, color tag), **1–99 cycles or Infinite Loop**, and optional per-preset alert overrides.
- **Rock-Solid Background Reliability:**
  - Android Foreground Service (`specialUse`) with persistent live countdown notification and quick `Pause`/`Resume`, `Next`, and `Stop` actions.
  - Exact Doze wakeup alarms (`AlarmManager.setExactAndAllowWhileIdle`) + timed transition WakeLock + persisted snapshot survival across process death and task swipe.
  - Built-in Background Reliability health checks in Settings (Battery Optimization exemption, Exact Alarms, Notifications).
- **Industrial Alerts & Bilingual TTS:**
  - Loud synthesized Alarm-stream tones (`USAGE_ALARM`) + device default alarm option.
  - Heavy vibration waveform (`USAGE_ALARM`).
  - Automatic English & Arabic Text-to-Speech (auto-detects script per phase name and sanitizes separators like `|`).
  - Optional 5-second countdown warning beeps.
- **Bilingual (Arabic RTL & English LTR) Industrial Dark UI:**
  - Instant in-app language switcher (`System` / `English` / `العربية`).
  - High-contrast dark theme with dynamic phase accent colors, large tabular monospace digits, Portrait & Landscape dashboard layouts, Keep Screen On, and Show Over Lock Screen options.
- **In-App Updater (GitHub Releases):**
  - Checks `https://api.github.com/repos/aliazizdbab/cycle-ops-timer/releases/latest`, displays release notes, downloads the signed APK with live progress, and triggers Android's package installer via `FileProvider`.

## Releases & CI/CD
- Pushing to `main` runs unit tests, builds the signed release APK, and uploads it as a GitHub Actions workflow artifact.
- Pushing a version tag (e.g. `git tag v1.0.1 && git push origin v1.0.1`) runs unit tests, builds the signed release APK, and automatically publishes an official **GitHub Release** with the ready-to-install `.apk` attached.
