# OwOCalendar

**English** · [Français](README.fr.md)

Native Android app (**Kotlin + Jetpack Compose**, API 29–35) that syncs a **Skello (ICS)** work schedule and automatically arms your bedtime, wake-up alarm, and departure reminders — engineered to survive overnight Doze and Samsung One UI battery restrictions.

## Default Alerts per Shift

| Alert | Default timing | Type |
| --- | --- | --- |
| 🌙 **Bedtime** | `10h` before shift | High-priority notification |
| ⏰ **Wake-up** | `60 min` before shift | Full-screen alarm (`AlarmClock`, `USAGE_ALARM`, vibration, snooze) |
| 🚶 **Departure** | `30 min` before shift | High-priority notification |

> Every offset, the ICS URL, and alarm options (gradual fade-in, snooze, vibration, sync interval) can be customized in **Settings**.

## Features

- **Automatic day-off filtering**: skips weekly days off (`Repos hebdomadaire`), vacations, sick leave, public holidays, and 24h midnight-to-midnight events.
- **Split-shift merging**: groups consecutive shift blocks separated by a meal/rest break (≤ 3h by default) so alerts fire once for the start of the workday.
- **Overnight reliability (Doze & Samsung One UI)**:
  - Uses `AlarmManager.setAlarmClock()` for the wake-up alarm (wakes the device from Deep Doze and displays the system alarm icon).
  - Uses `AlarmManager.setExactAndAllowWhileIdle()` for bedtime and departure notifications.
  - Launch checklist guiding you through `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` (Android 14/15), and battery optimization exemption.
  - Automatically restores all alarms from local cache after reboot, app update, or DST/timezone changes.
- **Battery-friendly sync**: periodic `WorkManager` sync with conditional HTTP (`ETag` / `If-Modified-Since`).
- **Bilingual**: automatically follows your phone language (**English** & **French**).
- **Built-in tests**: trigger a 5-second lock-screen test alarm and test notifications straight from **Settings**.

## Installation

1. Download the latest APK from [**Releases**](https://github.com/RetroQuiCoule/OwOCalendar/releases/latest) and install it.
2. On first launch, enable the **4 permissions** on the *Overnight Protection* screen.
3. On **Samsung One UI**, open *App info → Battery → Unrestricted* (and add OwOCalendar to *Never auto sleeping apps*).
4. Paste your Skello ICS URL in **Settings** and verify with **Alarm (5s)** while your screen is locked.

## Build from Source

Requirements: **JDK 17** and **Android SDK (API 35)**.

```bash
./gradlew testDebugUnitTest assembleRelease
```

The generated APK is located at `app/build/outputs/apk/release/app-release.apk`.
