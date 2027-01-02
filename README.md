# Prayer times

An Android app that reminds you of the five daily prayers, shows the Hijri calendar, and points you to the qibla. Home screen widgets show the next prayer without opening the app. It has no ads, no account, and no internet access.

| Prayer times | Hijri calendar | Finding the qibla | Facing the qibla |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/prayer-times.png" width="180" alt="Prayer times screen showing Asr as the next prayer, a countdown, and the day's times from Tahajud to Isha"> | <img src="docs/screenshots/hijri.png" width="180" alt="Hijri calendar for Rajab 1448 with today in green, an important day in red, and three upcoming dates"> | <img src="docs/screenshots/qibla.png" width="180" alt="Qibla screen with a compass and the instruction Turn left 36 degrees"> | <img src="docs/screenshots/qibla-facing.png" width="180" alt="Qibla screen with a green compass and the message Facing the qibla"> |

## Features

### Prayer times

- Shows the next prayer, its time, and how long is left.
- Lists Fajr, Dhuhr, Asr, Maghrib, and Isha for today. After Isha, the list switches to tomorrow.
- Also lists Tahajud, Imsak, and Dhuha, in a different color because they are not obligatory prayer times.
- Draws the sun's path for the day, with a dot for each prayer.
- Shows the Hijri date, which changes at Maghrib. Tap it to open the calendar.

### Reminders

- A banner and a vibration at each of the five prayer times, never a sound.
- Tahajud, Imsak, and Dhuha reminders are off by default. Tap a row to turn its reminder on or off; the bell shows which are on.
- Vibrates even when the phone is on silent. It does not vibrate while Do Not Disturb is on.
- Reminders are scheduled again after the phone restarts.

### Widgets

| Next prayer | Prayer times |
|:---:|:---:|
| <img src="docs/screenshots/widget-line.png" width="320" alt="One-row widget showing Dhuhr 11:57, minus 1 hour, on the left and Asr 15:24, in 2 hours, on the right"> | <img src="docs/screenshots/widget.png" width="320" alt="Larger widget showing Asr at 15:23, a countdown, and the five prayer times"> |

- **Next prayer** takes one row. The left half shows the current prayer and how long ago it began; the right half shows the next prayer and how long is left. Both show full hours, or minutes and seconds when under an hour. Tahajud, Imsak, or Dhuha appears in smaller text when it falls between the two. The text scales to fill the widget.
- **Prayer times** shows the next prayer, a live countdown, and the five prayer times. Smaller sizes show only the next prayer.
- Both move to the next prayer by themselves. Tap a widget to open the app.

To add one, touch and hold an empty area of the home screen, choose **Widgets**, then **Prayer times**.

### Hijri calendar

- Shows one Hijri month, with the Gregorian date under each day. Swipe or tap the arrows to change month.
- Marks today with a green background and important days with red numbers.
- Lists the next three important days and how many days are left. Dates that depend on an official announcement, such as the start of Ramadan, are marked as estimated.
- **Date correction** moves the Hijri date back or forward by one day to match your local announcement.

The important days are Islamic New Year, Ashura, Mawlid, Isra Mi'raj, Mid-Sha'ban, the start of Ramadan, Nuzul al-Qur'an, Eid al-Fitr, the Day of Arafah, and Eid al-Adha.

### Qibla

- A compass that tells you how far to turn left or right, and turns green when you face the qibla.
- Corrects for the difference between magnetic north and true north.
- The compass sensor runs only while this screen is open.

The app follows the phone's light or dark theme.

## How times are calculated

Times are calculated on the phone. Prayer times use the criteria of Kemenag, Indonesia's Ministry of Religious Affairs:

| Setting | Value |
|---|---|
| Fajr | Sun 20° below the horizon |
| Isha | Sun 18° below the horizon |
| Asr | Shafi'i |
| Safety margin (ihtiyat) | 2 minutes |
| Imsak | 10 minutes before Fajr |
| Dhuha | Starts when the sun is 4.5° above the horizon |
| Tahajud | Start of the last third of the night, from Maghrib to Fajr |

Results can differ by a minute or so from other apps or a local mosque's schedule.

Hijri dates use Android's built-in Umm al-Qura calendar from Saudi Arabia. It can differ by a day from the dates set by Kemenag; use **Date correction** in the Hijri tab to adjust it.

## Location

The app updates your location each time you open it and saves it on the phone to schedule reminders. After travelling to another city, open the app once to update the times. The app has no internet permission; the city name comes from Android's own geocoding service.

## Setup

1. Allow location and notifications when the app asks.
2. If a battery warning appears, tap it and allow the app. Battery saving can delay reminders.
3. On Xiaomi phones, turn on **Autostart** in the app's info page. Otherwise reminders and widgets stop after a restart until you open the app.
4. Compare the Hijri date with your local calendar. If it differs by a day, change **Date correction** in the Hijri tab.

For an accurate compass, hold the phone flat and keep it away from metal and magnets.

## Build and install

Requires Android 8.0 or later on the phone, and JDK 17 or later with Android SDK 36 on the computer.

```bash
git clone https://github.com/fikrymaulana/prayer-times.git
cd prayer-times
./gradlew testDebugUnitTest assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

To try a reminder without waiting for a prayer time, install the debug build, open the app once and allow notifications, then run:

```bash
adb shell am broadcast -n id.jadwalshalat/.TestAlarmReceiver --ei seconds 15
```

The release build is signed with the debug key, which is fine for personal use. Use your own keystore before publishing.

## Project structure

The app is written in Kotlin with no runtime libraries. The code is in `app/src/main/java/id/jadwalshalat`:

| File | Purpose |
|---|---|
| `PrayerCalculator.kt` | Prayer times and qibla direction |
| `Scheduler.kt`, `Receivers.kt` | Schedule each reminder and handle restarts |
| `Notifier.kt` | Banner and vibration |
| `PrayerWidget.kt`, `NextPrayerWidget.kt` | Home screen widgets |
| `HijriCalendar.kt`, `HijriScreen.kt` | Hijri dates and the calendar screen |
| `MainActivity.kt` | Navigation, prayer times, location, and compass sensor |
| `SunArcView.kt`, `CompassView.kt` | Sun path and compass drawings |
| `Place.kt` | Saved location |

## License

Copyright 2026 Fikry Maulana. Licensed under the [PolyForm Noncommercial License 1.0.0](LICENSE.md).

You may use, change, and share this app for personal and other noncommercial purposes. Commercial use is not allowed without permission.

The Gradle wrapper files (`gradlew`, `gradlew.bat`, and `gradle/wrapper`) are part of Gradle and stay under the Apache License 2.0.

The Barlow font is copyright The Barlow Project Authors and is included under the [SIL Open Font License 1.1](licenses/Barlow-OFL.txt).
