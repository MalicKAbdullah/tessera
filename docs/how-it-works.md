# How Tessera works

Tessera is a Flutter app with a Kotlin widget engine. The engine draws every home-screen widget. The app is a gallery and editor that shows previews from the same engine. [ARCHITECTURE.md](ARCHITECTURE.md) has the engine internals and how to add a design.

## Collections

New widgets start in **Instrument**: clocks, gauges, dials and paper drawn as real objects in warm neutrals, with one accent colour for the whole home screen. [instrument.md](instrument.md) has its rules and how to add a widget. **Classic** holds the dot matrix, chronograph, ring gauge and other designs, with more control over background and text colour.

## Keeping widgets current

- Clocks turn on the minute while the screen is on and never wake the phone.
- A widget is redrawn only when what it shows has changed, checked about once a minute while the screen is on.
- Battery widgets redraw when power connects and when the phone wakes.
- Network speed updates every two seconds, only after you switch Live on, and stops with the screen.
- Weather comes from [Open-Meteo](https://open-meteo.com) about once an hour. Sun times use the place's own clock.
- After a restart, an update, or a time zone or language change, every widget is redrawn without opening the app.

## Set once

The app holds one place and one choice of hour format, date format, week start and units. A widget follows them unless its own settings say otherwise.

## Style

Six bundled typefaces (Doto, Space Grotesk, Inter Tight, JetBrains Mono, Instrument Serif, Oswald), each with the weights it ships, and size, letter spacing, accent, opacity and corners. The editor shows the controls that change the widget you are editing. The lines around a widget's main figure can be switched off one by one. Classic designs also take a text colour, padding and a solid, gradient, dot grid, grain, photo or clear surface.

## Built with

Kotlin (Canvas, RemoteViews, WorkManager), Flutter, Riverpod, go_router and [secure-suite-core](https://github.com/MalicKAbdullah/secure-suite-core). The fonts are under the SIL Open Font License, in `android/app/src/main/assets/licenses/`.

## Checks

```sh
flutter analyze
flutter test
cd android && ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug
```
