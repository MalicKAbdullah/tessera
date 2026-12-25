<div align="center">

# ◼️ Tessera: customizable home-screen widgets for Android

### Widgets, quietly yours.

Tessera, by Offlyne.

A growing library of home-screen widgets for time, weather, the calendar, your phone and your habits, each drawn natively, alive where Android allows, and styled exactly the way you like.

[![Get it on Offlyne](https://img.shields.io/badge/Get_it_on-Offlyne-4D7C0F?style=for-the-badge)](https://offlyne-store.vercel.app/tessera)
[![Download APK](https://img.shields.io/github/v/release/MalicKAbdullah/tessera?label=Download%20APK&style=for-the-badge&color=4D7C0F)](https://github.com/MalicKAbdullah/tessera/releases/latest)

</div>

> ### ◼️ Simple, but effective
> No accounts, no ads, no tracking. Tessera keeps your notes, photos and styles encrypted on your phone, never in a cloud backup, and only talks to the network for the weather and air quality of the cities **you** type in, and an update check you can switch off.

Every widget is drawn by a native Kotlin engine at the widget's real size, and the app's previews are that same rendering — what you tune is what lands on your home screen.

## ✨ Features

**Instrument**, the collection new widgets start in: flip clocks, gauges, dials and paper, drawn as real objects in warm neutrals with one accent colour you choose. It follows your phone's dark and light theme, and the lines around the main value can be switched off one by one.

- **Time:** flip clock, printed dial, segment display, slide rule, day dial, world clocks, station clock, word clock, next alarm
- **Weather:** thermometer, week sliders, a 24-hour temperature recorder, rain gauge, wind compass, UV meter, hygrometer, barometer, air quality
- **Sun and moon:** where the sun is, the next golden hour, the moon as it looks from your city
- **Calendar and dates:** tear-off date, wall calendar, week board, next ticket, day ruler, year glass, day counter, departure board
- **Battery:** gauge, cell, panel meter, a day's recording, connected accessories
- **Phone:** storage, memory, time since restart, switch keys, flashlight
- **Network:** speed and data used today, mobile data against your limit, Wi-Fi and mobile signal
- **Phone use:** screen time today and this week, top apps, unlocks, notifications
- **You:** habit switches, pegboard and button, steps, glasses of water, a record player that controls your music
- **Notes and photos:** clipboard checklist, pinned note, a new quotation each day, framed photos

**Classic**, the earlier collection:

**Clock** — Dot Matrix · Bold Stack · Chronograph (live analog hands) · Word Clock · Dual Time · Minimal with next alarm

**Battery** — Dot Cell · Ring Gauge with time to full · Segments with temperature, health and voltage · Big Numeric · 24-hour History

**Sun & Moon** — Moon Phase with a true terminator · Sun Arc · Sky Clock (24-hour day/night dial) · Golden Hour timeline · Day Length through the year — computed on the phone, no network

**Device** — System dashboard · Storage · Memory · Network with Wi-Fi signal · Uptime — no permissions to grant

**Also** — Calendar, Weather, Countdown and Note tiles

**Live, without draining you**
- Clocks turn on the minute while the screen is on and never wake the phone
- Battery reads the system's state at every draw and refreshes the moment you plug in and as soon as the screen wakes
- Subtle motion where Android supports it: pulsing LEDs, charging fills, a rippling level
- Weather from [Open-Meteo](https://open-meteo.com), with how fresh the reading is

**Make it yours**
- Six bundled families — Doto (dot matrix), Space Grotesk, Inter Tight, JetBrains Mono, Instrument Serif, Oswald — with a weight slider that steps through the weights each one has
- Size, letter spacing, accent, opacity and corners on every widget
- Classic widgets also take a text colour, padding and a solid, gradient, dot-grid, grain, photo or clear surface
- Per-design options: 12/24-hour, seconds, numerals, second city, and more
- Every widget on your home screen keeps its own design, style and content, so two weather widgets can show two cities; tap one to edit it in place

**Place it**
- **Add to home screen** from the editor at the size you picked, or long-press your home screen → Widgets → Tessera

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how the engine works and how to add a design.

## 🔑 Permissions — and why

| Permission | Why |
| --- | --- |
| **Internet** | City search, weather and air quality from Open-Meteo, and the optional update check, which contacts GitHub only, sends nothing about you and can be switched off in Settings. Nothing else is sent. |
| **Run at startup** | Redraws your widgets and restarts their refresh after the phone reboots. |
| **Calendar** | Asked for only when you add a calendar widget. Events are read on the phone and never leave it. |
| **Exact alarms** | Turns the minute on clocks drawn in your font. It never wakes the phone. |
| **Foreground service, notifications** | Only for widgets that update live, only after you switch Live on. Android requires a notification while it runs. |
| **Usage access** | Asked for only by screen time, app, unlock, monthly data and storage-share widgets. Read on the phone and never uploaded. |
| **Notification access** | Asked for only by the notification counter and the music widget. What a notification says is never stored or sent. |
| **Steps** (Health Connect, Android 15 and later) | Asked for only by the steps widget. Read-only. |
| **Nearby devices** | Asked for only to show the battery of connected accessories. It never scans or reads your location. |
| **Network and Wi-Fi state** | Shows whether you are connected, the Wi-Fi signal and the link speed. |

Weather uses the city you type, not your location — **no location permission**.

## 🚀 Getting Started

**Prerequisites:** [Flutter SDK](https://docs.flutter.dev/get-started/install) and Android Studio.

```sh
flutter pub get
flutter run
```

**Build a debug/release APK:**

```sh
flutter build apk --debug
flutter build apk --release
```

Run the checks:

```sh
flutter analyze
flutter test
```

> Home-screen widgets are **Android-only** for now. The app runs on iOS, but there are no iOS widget extensions yet.

## 🧱 Built With

- **Kotlin** — the widget engine: Canvas rendering, RemoteViews overlays, WorkManager refresh
- **Flutter** & **Dart** — the gallery and editor, on the Offlyne design system ([secure-suite-core](https://github.com/MalicKAbdullah/secure-suite-core))
- **Riverpod** (state) · **go_router** (navigation) · **Open-Meteo** (weather & geocoding)
- Fonts under the SIL Open Font License — see `android/app/src/main/assets/licenses/`

## 📄 License

[MIT](LICENSE) © 2026 Abdullah Malik — part of the [Secure Suite](https://github.com/MalicKAbdullah/secure-suite-core).
