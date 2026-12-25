# How Tessera works

Tessera is a Flutter app with a Kotlin widget engine. The engine draws every home-screen widget. The app is a gallery and editor that shows previews from the same engine. [ARCHITECTURE.md](ARCHITECTURE.md) has the engine internals and how to add a design.

## Designs

| Category | What is in it |
| --- | --- |
| Clock | Dot matrix, bold stack, chronograph with live analog hands, word clock, dual time, minimal with next alarm |
| Battery | Dot cell, ring gauge with time to full, segments with temperature, health and voltage, big numeric, 24-hour history |
| Sun and moon | Moon phase, sun arc, 24-hour sky clock, golden hour timeline, day length through the year |
| Device | System dashboard, storage, memory, network with Wi-Fi signal, uptime |
| Calendar, weather, countdown, note, photo | Agenda and month views, forecasts, days to a date, notes and checklists, photo albums |

## Keeping widgets current

- Time and date text is an Android `TextClock` in Tessera's typefaces, so it stays on the minute without alarms.
- Battery widgets read the system state at every draw. They redraw when power connects and when the phone wakes.
- Weather comes from [Open-Meteo](https://open-meteo.com) and shows the age of the reading.
- After a reboot, an update, or a time zone or language change, every widget is redrawn without opening the app.

## Style

Six bundled typefaces (Doto, Space Grotesk, Inter Tight, JetBrains Mono, Instrument Serif, Oswald) with weights from 100 to 900, size, letter spacing, text and accent colours, and solid, gradient, dot grid, grain or clear surfaces with their own opacity, corners and padding. Designs also have their own options, such as 12 or 24-hour time, seconds, numerals and a second city.

## Built with

Kotlin (Canvas, RemoteViews, WorkManager), Flutter, Riverpod, go_router and [secure-suite-core](https://github.com/MalicKAbdullah/secure-suite-core). The fonts are under the SIL Open Font License, in `android/app/src/main/assets/licenses/`.

## Checks

```sh
flutter analyze
flutter test
cd android && ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug
```
