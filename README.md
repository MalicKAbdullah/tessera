<div align="center">

<img src="assets/icon/icon.png" alt="Tessera icon" width="96">

# Tessera

Beautiful widgets for your home screen, from clocks and weather to battery and calendar, styled the way you like.

[![Latest release](https://img.shields.io/github/v/release/MalicKAbdullah/tessera)](https://github.com/MalicKAbdullah/tessera/releases/latest)
[![MIT licence](https://img.shields.io/github/license/MalicKAbdullah/tessera)](LICENSE)
[Tessera on the Offlyne store](https://offlyne-store.vercel.app/tessera)

</div>

<table>
  <tr>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/1-dark.webp"><img src="docs/screenshots/1-light.webp" alt="An Android home screen with a flip clock, thermometer, battery gauge, tear-off calendar and sunset widget from Tessera." width="100%"></picture></td>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/2-dark.webp"><img src="docs/screenshots/2-light.webp" alt="The Tessera gallery with placed widgets, ten accent colours, category tabs and a flip clock shown dark and light." width="100%"></picture></td>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/3-dark.webp"><img src="docs/screenshots/3-light.webp" alt="The editor with a battery gauge preview above theme, label, font and weight controls." width="100%"></picture></td>
  </tr>
  <tr>
    <td align="center">Home screen</td>
    <td align="center">Widget gallery</td>
    <td align="center">Widget editor</td>
  </tr>
</table>

Tessera is a free, open-source set of home screen widgets for Android. Put a clock, the weather, your calendar or a photo on your home screen, then choose fonts and colours so they match. It works on Android 8.0 or newer, has no ads and needs no account.

## Features

- **Time**: flip clock, dial, digital, world clocks, station clock, word clock and next alarm.
- **Weather**: temperature, the week ahead, rain, wind, UV, humidity, pressure and air quality for a city you type.
- **Sun and moon**: sunrise, sunset, golden hour and the moon tonight.
- **Calendar and dates**: today, the month, your next event and days left to a date.
- **Phone and network**: battery, connected earbuds or watch, storage, memory, live speed, data used and signal.
- **Screen time**: today, the week, top apps, unlocks and notifications.
- **Habits and health**: habits, steps and glasses of water, with buttons that work from the home screen.
- **Music, notes and photos**: player controls, checklists, notes, quotes and framed photos.
- **One look**: pick one accent colour, light or dark, and every widget matches. Each can still have its own font, weight and size, and you can switch off the extra lines.
- **Easy on the battery**: widgets redraw when something changes, and rest while the screen is off.

<table>
  <tr>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/4-dark.webp"><img src="docs/screenshots/4-light.webp" alt="A home screen with a dial clock, water counter, framed photo, day counter and checklist, with a teal accent." width="100%"></picture></td>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/5-dark.webp"><img src="docs/screenshots/5-light.webp" alt="Two battery widgets with storage, memory and mobile speed on a home screen." width="100%"></picture></td>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/6-dark.webp"><img src="docs/screenshots/6-light.webp" alt="Golden hour, moon phase, a six-day forecast, wind and air pressure on a home screen." width="100%"></picture></td>
  </tr>
  <tr>
    <td align="center">Another accent colour</td>
    <td align="center">Battery and device</td>
    <td align="center">Sun, moon and weather</td>
  </tr>
</table>

## Install

1. On your phone, open the [latest release](https://github.com/MalicKAbdullah/tessera/releases/latest).
2. Under Assets, download the file whose name ends in `arm64-v8a.apk`. It fits most phones made since 2017. If Android says the app is not compatible, download the one ending in `universal.apk`.
3. Open the downloaded file. Android says your browser is not allowed to install unknown apps. Tap Settings, allow it, go back and tap Install.
4. Google Play Protect may warn about an app it has not seen or ask to scan it. The source for this app is in this repository if you want to check it first.
5. Open Tessera, pick a design and tap Add to home screen. You can also long-press the home screen, tap Widgets and choose Tessera.
6. Tessera tells you when a new version is out. Tap the card to download it, then confirm the install. You can switch the check off in Settings.

## Privacy and permissions

Your widget designs, notes, dates, habits, cities, photos, last forecast and battery history stay on the phone, encrypted with AES-256-GCM. Android cloud backup and device transfer are switched off. Calendar events, notifications, steps and app use are read on the phone to draw a widget, and are never sent anywhere.

Network requests:

- When you search for a city, the text you type goes to Open-Meteo.
- While a weather widget is on your home screen, Tessera asks Open-Meteo for that city's forecast or air quality about once an hour. It sends the city's coordinates, not yours.
- Tessera asks `api.github.com` for the latest version when the app opens. You can switch this off.
- It downloads an update only when you tap to update.

There are no accounts, ads, analytics or crash reporting.

| Permission | Why | Optional |
| --- | --- | --- |
| Internet | Weather, air quality and updates | Used only for those |
| Network and Wi-Fi state | Show your connection, signal and link speed | No |
| Run at boot | Redraw widgets after a restart | No |
| Exact alarms | Turn clocks on the minute, without waking the phone | No |
| Foreground service, notifications | Keep a widget live, after you switch Live on | Yes |
| Calendar | Show events on calendar widgets | Yes |
| Usage access | Screen time, top apps, unlocks and data used | Yes |
| Notification access | Count notifications and control your music | Yes |
| Steps | Show your steps from Health Connect, on Android 15 or newer | Yes |
| Nearby devices | Show the battery of connected accessories | Yes |
| Install packages | Hand a downloaded update to Android's installer | Used only when you update |

A widget that needs access asks for it when you set it up. The rest work without it.

## Limits

- Widgets are Android only. There are no iOS widgets.
- Weather needs a connection. Offline, the last forecast stays.
- There is no backup or export of your widgets.
- Android does not let widgets animate freely, so motion is limited to a few short loops.

## Questions

### Is Tessera free?

Yes. It is free, open source under the MIT licence, and has no ads or paid tier.

### Does Tessera need my location?

No. For weather you type a city name. Tessera has no location permission.

### Do the widgets work offline?

Yes, except weather. The forecast comes from Open-Meteo and the last one stays on screen when you are offline.

### How do I add a widget?

Choose a design in Tessera and tap Add to home screen. You can also long-press the home screen, tap Widgets and pick Tessera.

### Can I back up my widgets?

No. Tessera has no backup or export.

## Build from source

You need Flutter 3.41.3 and the Android SDK.

```sh
git clone https://github.com/MalicKAbdullah/tessera.git
cd tessera
flutter pub get
flutter test
flutter build apk --release
```

Without `android/key.properties` the release build is signed with your debug key, so it cannot update an installed copy from GitHub.

[How it works](docs/how-it-works.md) describes the design.

## More from Offlyne

- [OpenLock](https://offlyne-store.vercel.app/openlock): Keeps your private apps private. Lock any app with a PIN or fingerprint, keep its notifications private and choose when it locks.
- [Vaultly](https://offlyne-store.vercel.app/vaultly): One safe place for your passwords, passkeys, cards and two-factor codes, ready to fill in when you sign in.
- [Aithra](https://offlyne-store.vercel.app/aithra): A private AI assistant that lives on your phone. Talk to it, ask about your photos and documents, and let it help with everyday tasks.
- [Budgetly](https://offlyne-store.vercel.app/budgetly): A complete picture of your money: spending, budgets, accounts and what you share with friends, all in one place.
- [Reflect](https://offlyne-store.vercel.app/reflect): A private journal for your thoughts, photos and moods over time.
- [Ledgerly](https://offlyne-store.vercel.app/ledgerly): Helps freelancers send invoices, follow payments and see what they earn.
- [DoseWise](https://offlyne-store.vercel.app/dosewise): Medication reminders for you and the people you care for.

## Licence

[MIT](LICENSE), copyright 2026 Abdullah Malik.
