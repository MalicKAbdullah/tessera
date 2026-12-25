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
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/1-dark.webp"><img src="docs/screenshots/1-light.webp" alt="An Android home screen with Tessera clock, battery and calendar widgets." width="100%"></picture></td>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/2-dark.webp"><img src="docs/screenshots/2-light.webp" alt="The Tessera gallery of widget designs grouped by category." width="100%"></picture></td>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/3-dark.webp"><img src="docs/screenshots/3-light.webp" alt="The editor with a widget preview above font, colour and background controls." width="100%"></picture></td>
  </tr>
  <tr>
    <td align="center">Home screen</td>
    <td align="center">Widget gallery</td>
    <td align="center">Widget editor</td>
  </tr>
</table>

Tessera is a free, open-source set of home screen widgets for Android. Put a clock, the weather, your calendar or a photo on your home screen, then choose fonts and colours so they match. It has no ads and needs no account.

## Features

- **Clocks**: dot matrix, analog, word clock, two time zones and next alarm.
- **Battery**: level, time to full, temperature and the last day.
- **Calendar and countdown**: your next events, a month view and days left to a date.
- **Weather**: the forecast for a city you type.
- **Sun and moon**: moon phase, sunrise, sunset and golden hour.
- **Phone**: storage, memory, network and time since restart.
- **Notes and photos**: a note, a checklist or your own photos.
- **Your style**: choose the typeface, colours and background.
- **Tap to edit**: each widget on the home screen keeps its own design.
- **Three sizes**: small, wide and large.

<table>
  <tr>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/4-dark.webp"><img src="docs/screenshots/4-light.webp" alt="A home screen with Tessera widgets in a different font and colour." width="100%"></picture></td>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/5-dark.webp"><img src="docs/screenshots/5-light.webp" alt="Battery, storage and memory widgets on a home screen." width="100%"></picture></td>
    <td width="33%"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/6-dark.webp"><img src="docs/screenshots/6-light.webp" alt="Sun, moon phase and weather widgets on a home screen." width="100%"></picture></td>
  </tr>
  <tr>
    <td align="center">A second style</td>
    <td align="center">Battery and device</td>
    <td align="center">Sun, moon and weather</td>
  </tr>
</table>

## Install

1. On your phone, open the [latest release](https://github.com/MalicKAbdullah/tessera/releases/latest).
2. Under Assets, download the file named `app-arm64-v8a-release.apk`. It fits most phones made since 2017. If Android says the app is not compatible, download `app-release.apk`.
3. Open the downloaded file. Android says your browser is not allowed to install unknown apps. Tap Settings, allow it, go back and tap Install.
4. Google Play Protect may warn about an app it has not seen or ask to scan it. The source for this app is in this repository if you want to check it first.
5. Open Tessera, pick a design and tap Add to home screen. You can also long-press the home screen, tap Widgets and choose Tessera.
6. Tessera tells you when a new version is out. Tap the card to download it, then confirm the install. You can switch the check off in Settings.

## Privacy and permissions

Your widget designs, notes, dates, city, photos, last forecast and battery history stay on the phone, encrypted with AES-256-GCM. Android cloud backup and device transfer are switched off. Calendar events are read when a widget is drawn and are not saved. 

Network requests:

- When you search for a city, the text you type goes to Open-Meteo.
- While a weather widget is on your home screen, Tessera asks Open-Meteo for that city's forecast about once an hour. It sends the city's coordinates, not yours.
- Tessera asks `api.github.com` for the latest version when the app opens. You can switch this off.
- It downloads an update only when you tap to update.

There are no accounts, ads, analytics or crash reporting.

| Permission | Why | Optional |
| --- | --- | --- |
| Internet | Weather and updates | Used only for those |
| Network state | Show your connection on network widgets | No |
| Run at boot | Redraw widgets after a restart | No |
| Wake lock, foreground service | Added by Android's background work library to refresh widgets | No |
| Install packages | Hand a downloaded update to Android's installer | Used only when you update |
| Calendar | Show events on calendar widgets | Yes |
| Shared storage | Declared by a file-opening library. Tessera never asks for it | Not requested |

## Limits

- Widgets are Android only. There are no iOS widgets.
- Weather needs a connection. Offline, the last forecast stays.
- There is no backup or export of your widgets.
- Android does not let widgets animate freely, so motion is limited to a few short loops.
- Letter spacing does not apply to live clock text.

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
