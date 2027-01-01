# Tessera architecture

Tessera is a Flutter app with a native Kotlin widget engine. The engine draws
every home-screen widget; the Flutter app is a catalog, an editor and a
preview window onto that same engine.

```
Flutter (lib/)                          Kotlin (android/app/src/main/kotlin/…/tessera)
─────────────                           ────────────────────────────────────────────
Gallery / Editor ── MethodChannel ──▶  EngineChannel ─▶ Registry (designs)
  catalog, render, pin, bind,           "tessera/engine"   │
  setContent, placed, specimen                              ▼
                                        Engine ─▶ Renderer ─▶ RemoteViews ─▶ launcher
                                          ▲         │ Scene (Canvas in dp + overlays)
                     providers, ticker,   │         ▼
                     workers, receivers ──┘      data/ (battery, weather, alarm, content, sky, device)
```

## Engine (`engine/`)

| File | Role |
| --- | --- |
| `Model.kt` | `Category`, `SizeClass`, `Signal`, `Toggle`, and the `WidgetDesign` interface. |
| `Registry.kt` | Concatenates the per-category design lists (gallery order), checks them against the slots, and builds the catalog JSON for Dart. |
| `Slots.kt` | One `AppWidgetProvider` per category × size (`Slot`); enables only slots some design fills. |
| `Instances.kt` | Per-`appWidgetId` binding (design id + `Style`, in the vault) and the last live key. |
| `Engine.kt` | Resolves an id to its binding, renders it per launcher size, and decides what to redraw. |
| `WidgetSizes.kt` | `WidgetSizes`: the boxes a launcher lays a widget out in. `WidgetTap`: the intent that opens a widget's editor. |
| `TapTarget.kt` | `TapChoice`: what the user chose a widget's tap to open. `TapTargets`: the phone pages offered per category and the click's `PendingIntent`. |
| `Renderer.kt` | Draws the surface and design into a bitmap, attaches overlays, returns `RemoteViews`. |
| `Scene.kt` | The drawing API a design gets: canvas in dp, paints, fitting, overlays. |
| `Style.kt` | v2 style JSON (mirror of `widget_style.dart`). |
| `Fonts.kt`, `FontTable.kt` | Bundled families and faces; `FontTable.kt` is generated. |
| `Live.kt` | Live ticker, workers, pin/tick/system receivers. |

Providers live in `widgets/Providers.kt` (package `…tessera.widgets`) because
v0.1 registered its providers under those class names; keeping them means
widgets placed on v0.1 survive the update. They hold no logic.

### How a widget is drawn

1. `Engine.render(id)` finds the slot (from the provider class), the binding
   (a widget placed without choosing is bound to its slot's default at its
   first draw) and every box the launcher
   lays the widget out in (`WidgetSizes`). Android 12+ launchers report each
   size (portrait, landscape, each display of a foldable or tablet) in
   `OPTION_APPWIDGET_SIZES`; Tessera draws one RemoteViews per size and hands
   the launcher the size map, so it picks the layout for the box it uses.
   Earlier launchers report a min/max range, and only the current
   orientation's box (`MIN_WIDTH` × `MAX_HEIGHT` in portrait, `MAX_WIDTH` ×
   `MIN_HEIGHT` in landscape) can be drawn. The bitmap is stretched to its
   view (fitXY) while overlays are positioned in pixels, so a bitmap drawn
   for another box would drift away from its overlays. It re-renders on
   `onAppWidgetOptionsChanged`, so resizing redraws at the new size.
2. `Renderer` makes a bitmap at `min(density, √(maxPixels / (w·h)))` px per
   dp, where `maxPixels` is 900 000 or half the size's share of the bitmap
   budget, whichever is smaller. The host's budget (1.5 screens of ARGB,
   `PhotoMath.remoteViewsBudget`) is split equally across the sizes; above
   the cap the ImageView upscales slightly.
3. The canvas is scaled so designs draw in dp. The style's surface (solid,
   gradient, dot grid, grain, transparent, photo) is painted and clipped to
   the corner radius, then `design.draw(scene)` runs.
   Rectangular designs share a 30 dp corner (`Style.CORNER`) and 16 dp
   padding by default; dials, the sticky note and the boarding pass choose
   their own shape, and photo designs and the month grid pad tighter.
   Instrument designs that follow the phone's theme are drawn twice, sharing
   the budget, and the launcher shows the bitmap for its own theme
   (`RemoteViews.setIcon`, Android 12+); see [instrument.md](instrument.md).
4. Overlays the design declared are added as nested RemoteViews in
   `widget_frame.xml`'s overlay container, positioned by padding in px.
   Each overlay fills the frame, so each carries the widget's tap as well as
   the root.

### Overlays: what makes widgets live without waking the phone

Android widgets cannot run code per frame. Tessera uses only what RemoteViews
supports natively:

| Overlay | Used for | Cost |
| --- | --- | --- |
| `Scene.seconds` → `TextClock` | Ticking seconds, in the phone's own font (below). | None |
| `Scene.analogHands` → `AnalogClock` | Analog hands over a bitmap dial. Hand tint is remotable from API 31; earlier, light or dark prebuilt hands are chosen by luminance. | None |
| `Scene.flipper` → `ViewFlipper` (autoStart) | Short loops: LED pulse, charging fill, gauge glow, ripple. Frames are small bitmaps of just the moving region. | Runs only while the home screen is visible |

**Times and dates are drawn.** From Android 12 launchers inflate widgets in a
restricted context that loads no font resources, so a TextClock is in the
phone's own font whatever the user picked. `Scene.clock` draws the text in the
user's font at a size that fits every string its pattern can show, and
a design built on `DrawnClock` is redrawn as the minute turns. Android 12 lets
the user take exact alarms away; the widget then says so instead of showing a
time that may be late.
Seconds would need a redraw every second, so they alone are left to the
launcher, and the editor's preview shows them in the same font.

### Freshness

Everything a bitmap shows that no overlay keeps current is covered by a
**live key**: `WidgetDesign.liveKey(inputs)` returns a string describing what
the bitmap shows (e.g. `"83|true|AC"` for battery, `"14"` for an hour ruler).
The engine stores the key per instance and redraws only when it changes.

| Trigger | What happens |
| --- | --- |
| **Live ticker** (`LiveTicker`, ~1 min, `AlarmManager.RTC`) | Non-wakeup: never wakes the device, fires as soon as it wakes. Runs only while some placed widget has a live key. Exact, on the minute, while a placed design has `Cadence.MINUTE`. Replaces `ACTION_SCREEN_ON`, which manifest receivers cannot get. |
| **Charging trigger** (WorkManager, `requiresCharging`) | Armed whenever a battery design renders unplugged; runs the moment power connects. `ACTION_POWER_CONNECTED`/`DISCONNECTED`/`BATTERY_LOW`/`OKAY` are not delivered to manifest receivers since Android 8. |
| **Periodic refresh** (WorkManager, 15 min) | `Engine.tick`: redraws anything whose key moved. |
| **Weather** (WorkManager, 60 min, network; scheduled only while a placed widget shows the forecast) | Fetches Open-Meteo for every city a placed widget shows, one cached forecast per city, then redraws `Signal.WEATHER` designs. For the cities of widgets with `Signal.AIR` the same worker fetches the air quality forecast (`data/Air.kt`). Also runs when a place is chosen, when the app opens, and from the live ticker and 15-minute refresh whenever a weather widget is placed and a city's cache is stale (>30 min or an older `CACHE_VERSION`). A failed fetch (network, non-200, unparseable body) retries, keeps the last good forecast and does not hold up the other cities. |
| **Calendar changes** (WorkManager content-URI trigger on `CalendarContract.CONTENT_URI`) | Runs a few seconds after any event is added, edited or removed, even with the app closed; redraws `Signal.CALENDAR` designs and re-arms itself (triggers are one-shot). Armed only while READ_CALENDAR is granted. |
| **Live service** (`LiveService`, 2 s, foreground service) | Runs only while a placed widget has the Live option on, and ticks only while the screen is on and unlocked; see [instrument.md](instrument.md). |
| **App foreground** (`MainActivity.onResume`) | Redraws everything; a runtime battery receiver redraws on every level/plug change while the app is open. |
| **System events** (`SystemEventsReceiver`) | Boot, package update, time set, time zone and locale changes run `Engine.restore` on a worker thread (`goAsync`): enable slots, schedule the jobs, redraw every widget and re-arm the ticker, without the app being opened. A fully removed app does the same. A change of the next alarm redraws the `Signal.ALARM` designs. |

A render, refresh or tick pass draws each widget on its own: one that throws
keeps its last bitmap and is logged, the rest are still drawn, and the ticker
is re-armed even when a pass fails.

Data is read at render time (`data/Data.kt` is a lazy per-render bag), so a
bitmap is never older than the render that produced it. Battery comes from the
sticky `ACTION_BATTERY_CHANGED` intent plus `BatteryManager` (level, status,
plug type, temperature, voltage, health, `computeChargeTimeRemaining` on API
28+). `BatteryHistory` samples the level on each render/tick for 24-hour
charts and drain estimates. Calendar events come from a `CalendarContract.Instances`
query over the next 14 days (visible calendars, declined invitations dropped,
all-day events re-anchored to local midnight); calendar live keys include an
event fingerprint, so the live ticker also catches changes within a minute.

**Access.** `engine/Access.kt` lists everything the user must allow, with the
words that explain it. A design names one in `access`, or an option in
`Toggle.Switch.access`; the editor then shows a rationale sheet, the system
dialog (`requestAccess`), or the settings page once the system no longer asks
(`access` reports `granted`, `ask` or `blocked`). Without READ_CALENDAR every calendar design draws its
date-only state with a small "connect calendar" hint.

Sun & Moon is computed offline in `data/Astronomy.kt` (NOAA solar equations;
Meeus ch. 48–49 for lunar illumination and phase instants), tested against
PyEphem references in `AstronomyTest`. Sky designs use the widget's place;
before one is set they draw "set a place". Device data (`data/Device.kt`) uses only permission-free APIs:
`StatFs` on the data partition, `ActivityManager.MemoryInfo`,
`SystemClock.elapsedRealtime`, and `NetworkCapabilities` (normal
`ACCESS_NETWORK_STATE`; Wi-Fi RSSI from API 29). Both categories refresh
through their live keys on the existing ticker.

### Place

`data/AppPlace.kt` keeps the app's place as one vault document. A widget's
content with no city follows it (`Data.content`); one with a city keeps it.
Weather workers fetch for every place a placed widget shows, and
`ContentStore.sweep` keeps the app place's forecasts. A city that an earlier
version kept as the `draft.city` content becomes the app's place once, and
placed widgets showing that very city become followers.

`data/PhoneLocation.kt` reads the platform's `LocationManager` under
ACCESS_COARSE_LOCATION, asked for when the user taps Use my location. The
coordinates are rounded to two decimals before they are stored or sent, and
the place takes the phone's time zone. `City.fromPhone` marks such a place:
as the app's, it is read again when the app is opened and written only when
the rounded position changed. No worker or widget reads the location.

### Formats

`engine/Formats.kt` is the only place a time, date, week start or measure is
worded; `SharedFormattingTest` fails on a design that formats by itself. A
design lists what it shows in `formats`. Each format has an app value, stored
like the accent, and a widget's style stores `app` (or nothing) to follow it.
`SceneInputs.redrawKey` adds the values in effect to the design's live key.

### Photos

The editor's photo controls open the system photo picker (`ACTION_PICK_IMAGES`,
or the document picker before it), so no storage permission is requested.
`PhotoStore` (`data/Photos.kt`) decodes each pick once, rotates it upright
from EXIF, downscales it so its short side is at most the screen's short side
(`PhotoMath.storedSize`) and seals the JPEG into the vault (see Data at rest).
Each photo widget lists its own album of up to 12 photos and a caption in its
content; a photo is deleted with the last widget that lists it. At render time a design
decodes one photo at a time with an `inSampleSize` just large enough for its
region and recycles it after drawing. A RemoteViews may carry at most 1.5
screens of ARGB bitmap memory (`PhotoMath.remoteViewsBudget`);
`PhotoMath.flipperPlan` fits the Shuffle flipper's frames into what the main
bitmap leaves, lowering frame resolution first and frame count second.

The editor's Photo surface picks one image through the same pipeline into
the vault, with an id that is a hash of its content. Styles (drafts and
placed widgets) refer to it by that id and outlive any album change, so these
images are never deleted.

### Content per widget

What the user gives a widget (a city, a note or checklist, own quotes, a countdown, photos)
belongs to that placed widget. `ContentStore` keeps one vault document per
owner: `contents/<widget id>`, or `contents/draft.<kind>` for the next widget
of a `ContentKind`, filled in before it is placed. `Data.of(content)` gives each
widget its own view while the phone's readings are shared across a pass.

- The editor's `contentProvider` is keyed by what is being edited. A placed
  widget is saved shortly after each edit; content chosen in the launcher's
  configure step travels with `finishConfigure`. A pinned widget's waits in
  `contents/pin.<token>` for the pin callback, which carries only the token (the
  content can be larger than an intent holds) and also empties the draft.
- A new widget's main button names what is missing until there is something
  to show (`ContentKind.isIn`).
- Previews of a design that belongs to no widget use the newest widget's
  content of that kind, then the draft, then a sample.
- Versions up to 0.5.0 shared one set of content. `Instances.settleExisting`
  runs once and gives every placed widget a copy of what it showed
  (`data/SharedContent.kt`); content no widget showed becomes the draft.
  `ContentStore.sweep`, once per process with the first window, removes the
  shared documents, photos no widget lists and forecasts for unused cities.

### Data at rest

Everything the user typed or chose is AES-256-GCM encrypted under one random
256-bit data key, in core_crypto's payload layout (salt | nonce | ciphertext |
tag), so either side of the channel opens the other's files.

- **The key** is owned natively (`security/DataKey.kt`), because widgets draw
  from receivers and workers without a Flutter engine. It is wrapped by a
  non-exportable AES key in the Android Keystore and the wrapped bytes live in
  `no_backup`. A missing key while sealed data exists throws `DataKeyLost`
  rather than starting an empty store.
- **The engine's documents** (`security/Vault.kt`, `files/vault/engine`):
  each widget's content and binding, a forecast per city, battery
  history, photos, and photo surfaces. `Vault.key` is the single entry
  point, so whichever runs first after an update (the app, a launcher update,
  the boot or package-replaced receiver, a worker) seals v0.3.0's plaintext
  first (`security/LegacyPlaintext.kt`).
- **The app's documents** (`data/vault.dart`, `files/vault/app`):
  style drafts and settings, sealed with core_crypto under the key the
  `vault` channel call returns. `TesseraStore` keeps them in memory for
  synchronous reads; `migratePlaintext` moves v0.3.0's shared preferences in.
- **Left in plain storage:** progress flags (intro seen, schema), the
  appearance mode core_theme keeps, and live keys (dates, levels, counts).
  None is something the user typed or chose.

Backup and device-to-device transfer are off (`allowBackup="false"`,
`data_extraction_rules.xml`), so nothing leaves the phone.

### Previews are the widget

The launcher's widget picker shows generated previews from Android 15
(`PickerPreviews`) and each provider's `previewImage` before it, drawn from the
same designs by `PickerImagesTest` (see [instrument.md](instrument.md)).

`EngineChannel.render` builds the exact `RemoteViews` the launcher receives,
inflates it with `RemoteViews.apply`, attaches it off-screen (TextClock and
AnalogClock only read the time once attached), draws the view tree and returns
a PNG. The gallery, editor, pin dialog (`EXTRA_APPWIDGET_PREVIEW`) and home
screen therefore show the same pixels.

### Placing and binding

- **From the app:** `pin` calls `requestPinAppWidget` on the slot for the
  chosen size with a mutable callback to `PinReceiver`, which binds the new id
  to the design and style. The editor then brings the home screen to the front
  (`showHome`): a launcher places pinned widgets only once it is in front, and
  one that finds several waiting can crash and lose them all.
- **From the launcher picker:** providers declare `ConfigureActivity` with
  `reconfigurable`, so it opens as the widget is added and again from the
  launcher's long-press menu. A widget without a chosen design gets the Flutter
  gallery filtered to the slot; one that has a design goes to its own editor,
  as a tap does (`ConfigureActivity.editorOf`).
- **Edits stay off the main thread:** Flutter draws on it, so the editor's
  calls and the redraws the app starts run in order on `Engine.inBackground`.
  Workers and receivers draw at the same time; `Engine.push` takes them one by
  one and reads the binding in its turn, so the last picture sent is current.
- **Changing the design** of a placed widget: its editor's "Change design"
  opens the same filtered gallery (`/widget/<id>/designs`) and binds the
  design tapped.
- **What a tap opens:** each placed widget's binding holds the user's choice:
  its editor (no choice), a page of the phone, or an installed app by its
  launcher activity. `TapTargets.pages` is the one table of pages per
  `Category`; the catalog carries those this phone resolves and may start, and
  every intent in it has a match in the manifest's `<queries>`. A page or app
  that is gone leaves the tap on the editor, and removing an app redraws the
  widgets. A widget showing something only its editor settles (a notice) opens
  the editor whatever the choice (`Scene.needsEditor`). Designs whose own tap
  zones cover them (`takesEveryTap`) offer no choice. The editor of any widget
  is reached from the gallery's "On your home screen" row and from the
  launcher's reconfigure.
- **Editing a placed widget:** its editor tap fires `WidgetTap`'s
  PendingIntent: explicit to `MainActivity`, the widget id as request code
  and extra, immutable, `CLEAR_TOP|SINGLE_TOP` so a running app gets it in
  `onNewIntent`. On a cold start `main()` reads the launch target before
  building the router and starts at `/widget/<id>` (gallery beneath it);
  while running, the target is pushed over the channel and routed the same
  way. The editor reads the widget's binding fresh each time it opens and
  binds changes live (debounced; an edit made just before leaving is still
  bound). A widget removed before or during editing shows a "gone" state,
  and `bind` refuses ids no longer on the home screen.

## App chrome (`lib/src/core/`)

The chrome is an Offlyne app ("Tessera, by Offlyne") built on
[secure-suite-core](https://github.com/MalicKAbdullah/secure-suite-core)'s
`core_theme`, `core_ui`, `core_star` and `core_update`, pinned by commit in `pubspec.yaml`.
The widgets are the user's content and keep their own faces and colours.

| Piece | Where | Role |
| --- | --- | --- |
| Theme | `theme.dart` | `AppTheme.build` with `AppAccents.tessera`: the suite's neutrals, Mona Sans type and component themes, in Tessera's lime (`#4F7300` ink on light surfaces, `#D4FF3A` on dark). Widgets read colours from `SuiteColors.of(context)`. |
| Tokens | `design/tokens.dart` | `Gap` and `Radii` on `AppSpacing`; `stageColors`, the wallpaper stand-in behind previews; `Motion`, durations and curves from `AppMotion` plus the press and stage springs and `Motion.reduced`. |
| Motion | `motion/motion.dart` | `Pressable` (spring press to 0.97 + selection haptic), `Entrance` (staggered rise and fade), `SpringResponse` (stage spring on each edit). |
| Appearance | `features/settings/` | `AppearanceController` is loaded before `runApp` and bound to `themeMode`; Settings offers System, Light and Dark first. On resume the stored choice is re-read, since the launcher's configure screen runs a second engine. |
| Updates | `features/settings/settings_providers.dart` | `GithubUpdateService` for this repo; the gallery shows `UpdateBanner` for a newer release (installs need `REQUEST_INSTALL_PACKAGES`), and Settings has "Check on open" and "Check now". |
| Star request | `features/settings/settings_providers.dart` | `core_star`'s card on the gallery, once a widget is placed and no update banner shows, and its row in Settings. It sends nothing; the buttons open the project page. |

- Buttons, segmented controls, chips, settings rows, banners and empty states
  come from `core_ui`. The editor-only controls (swatches, sliders, font
  cards, size picker, preview stage) are local and drawn with `SuiteColors`.
  The size and option picker draws the suite's segmented control locally
  because option labels can be longer than a segment.
- The launcher icon, monochrome layer and native splash (tile and "by Offlyne"
  endorsement) come from core's brand kit, `brand/icons/tessera/`: an ink
  2×2 mosaic with the family dot on a lime tile.
- The first-launch intro (`features/intro/intro_overlay.dart`) plays over the
  gallery once: the app tile lands, the name rises, and the tile flies into
  the gallery header. `TesseraStore.introSeen` records it. The launcher
  configure flow never shows it.
- Previews stay native PNGs; motion is applied to the containers around
  them. `NativePreview` fades each new render over the previous one and
  drops covered frames once the new one is opaque.
- The gallery card preview and the editor stage share a hero tag
  (`designHeroTag` / `placedHeroTag`).
- Every animation reads `Motion.reduced` (the system "remove animations"
  setting) and settles instantly when it is on.

## Visual verification

Every design is rendered on the JVM by the real engine path
(`Renderer.draw`, the same call `Renderer.build` makes) with Robolectric's
native graphics, so text, paths and bitmaps go through real Skia. Nothing
needs a device or emulator.

| Piece | Role |
| --- | --- |
| `visual/Fixtures.kt` | Fixed data: Wednesday 30 Sep 2026 09:41 in Berlin, battery 64 % (82 % charging, 9 % with no history), a Berlin forecast, a day of calendar events, countdown, note, checklist, three procedurally painted JPEG photos, device stats. `FixedData` overrides every `Data` source. |
| `visual/Shots.kt` | The shot list: design × size × {light, dark} × the category's data states (full, empty, calendar denied, weather waiting/offline, battery charging, device offline). Draws the widget at 420 dpi (2.625 px/dp, capped by `Renderer.bitmapScale`) and composites its overlays. |
| `WidgetScreenshotTest` | One test per category; records or compares each shot as a golden under `android/app/src/test/snapshots/<category>/` (stored at half resolution). |
| `ClockFitTest` | Every drawn time and date in every font, size and hour format: in the user's font, one size all day, inside the tile, and redrawn when it changes. |
| `ContactSheetTest` | Writes one PNG per category (rows: design × size, columns: theme × state) when given a folder. |

**Themes.** A design's shipped defaults are used for the theme they belong to
(light or dark surface); for the other theme the colours are swapped to the
brand palette (dark: `#F2F3F5` on `#0B0C0E` with lime `#D4FF3A`; light:
`#16171A` on `#F2F3F5` with `#2F6BFF`), keeping font, surface kind and
toggles.

**Overlays in screenshots.** TextClock, AnalogClock and ViewFlipper only
draw inside a launcher, so the test composites them into the bitmap: seconds
are drawn in the system font, where glyph placement can differ from a real
TextClock by a pixel or so; analog hands point at 09:41; a flipper shows its
first frame.

```sh
cd android
./gradlew :app:verifyRoborazziDebug            # compare with the goldens (CI runs this)
./gradlew :app:recordRoborazziDebug            # rewrite goldens after an intentional change
./gradlew :app:testDebugUnitTest --tests '*ContactSheetTest' -Ptessera.sheets=/tmp/sheets
```

A failed comparison leaves `*_compare.png` diffs in
`build/app/outputs/roborazzi/`. Commit re-recorded goldens with the change
that caused them.

Flutter chrome has goldens too: `test/goldens/` covers the gallery, editor,
intro and settings in light and dark at 412×915 with a fake engine
(`flutter test --update-goldens test/goldens` to rewrite). Their comparator
tolerates small font rasterisation differences between macOS and Linux.

## Customization model (`lib/src/features/widgets/models/widget_style.dart`)

`WidgetStyle` v2, shared verbatim with Kotlin:

```json
{"v":2,"font":"dot","weight":700,"scale":1.0,"tracking":0.0,
 "text":4294111467,"accent":4292149050,
 "bg":{"kind":"solid|gradient|dots|grain|transparent|photo","color":…,"color2":…,"angle":135,"photo":null},
 "opacity":1.0,"radius":30,"padding":16,"toggles":{"hours":"24","pulse":true}}
```

- **Weight** is any 100–900 value snapped to the nearest face the family
  ships (`snapWeight` in Dart, `Fonts.face` in Kotlin — same rule).
- **Toggles** are per design; a missing key means the design's default.
- **Migration:** a style without `v` is v0.1 and becomes v2 on read
  (`WidgetStyle.fromV1`: Inter Tight at the same weight, solid surface, 20dp
  padding). At first launch `migrateFromV1` turns each kind's v0.1 style into
  the draft of its successor design and binds widgets placed on v0.1.

Drafts (the style being tuned for a design before pinning) live in the app's
encrypted documents; placed widgets own their binding natively.

## Fonts

| Key | Family | Faces |
| --- | --- | --- |
| `dot` | Doto | 300 400 500 700 900 |
| `grotesk` | Space Grotesk | 300 400 500 700 |
| `sans` | Inter Tight | 100 300 400 500 700 900 |
| `mono` | JetBrains Mono | 300 400 500 700 |
| `serif` | Instrument Serif | 400 |
| `condensed` | Oswald | 300 400 500 700 |

Static, Latin-subset instances under `res/font/`, SIL OFL 1.1 (licences in
`assets/licenses/`). To add a face: drop `<family>_<weight>.ttf` into
`res/font/` and add it to its family in `engine/FontTable.kt`.

Doto's colon and full stop are crosses of dots that read as "‡" and "+";
text containing them is drawn with `DotText`, and the Dot Matrix clock draws
its colon as two round dots between the hours and the minutes.

## Taps inside a widget

A design marks a rectangle with `InstrumentKit.tap`; `Renderer` lays a clickable
view over it, above the tap on the rest of the widget, and `WidgetAction` carries the action
out. Android lets an app switch the torch and control a media session, but not
toggle Wi-Fi or Bluetooth, so those zones open the system's control.

## Designs are self-contained per category

```
designs/
  instrument/               the Instrument collection: kit, palette, extras, base design
  Kit.kt                    shared drawing helpers (read-only for design work)
  DotText.kt                Doto text with its colon and full stop drawn as round grid dots
  classic/ClassicTile.kt    the v0.1 tile shared by the *.classic designs
  <category>/
    <Category>Designs.kt    val <category>Designs = listOf(...)   ← the category's registry
    <Name>.kt               one object per design
    <Category>Kit.kt        optional helpers private to the category (internal)
```

`Registry.designs` is `clockDesigns + batteryDesigns + …` and never changes
when a design is added. Every category has a provider at all three sizes
(2×2, 4×2, 4×4); receivers of slots no design fills yet ship
`android:enabled="false"`, and `Slots.syncEnabled` (app start, package update)
enables a slot once a design supports its size. Adding a design to an existing
category therefore touches only `designs/<category>/` and tests.

## How to add a design

New designs belong to the Instrument collection and follow
[instrument.md](instrument.md). The steps below apply to both collections;
only the drawing differs.

Work only inside `designs/<category>/` (plus a test file). Steps:

1. **Create** `designs/<category>/<Category><Name>.kt`, package
   `com.malickabdullah.tessera.designs.<category>`, with an `object`
   implementing `WidgetDesign`:
   - `id` = `"<category>.<name>"` (lowercase). Stored per placed widget:
     never rename or remove one. `Registry` rejects a missing category prefix
     and duplicates at start-up.
   - `category`, `name` (gallery title), `blurb` (one sentence).
   - `sizes`: any of `SizeClass.SMALL` (2×2, 170×170 dp), `WIDE` (4×2,
     350×170 dp), `LARGE` (4×4, 350×350 dp). These are the preview sizes; on
     the home screen the design is drawn at the widget's real size, so lay
     out relative to `s.box`, never at fixed coordinates.
   - `defaults` = `Style.of(font, weight, text, accent, background, …)`;
     fonts are the keys in the Fonts table below.
   - `toggles`: `Toggle.Switch` / `Toggle.Choice` (reuse `hourFormatToggle`
     for clocks); read with `s.flag(key)` / `s.choice(key)`. The editor shows
     them automatically.
   - `signals`: data it depends on (`Signal` in `engine/Model.kt`).
   - `liveKey`: only if the bitmap shows something time- or data-varying that
     no overlay covers. A design showing the time extends `DrawnClock`.
   - `motion`: one sentence if it uses `s.flipper`; shown in the gallery.
   - `draw(s: Scene)`: draw in dp inside `s.box`. Use `s.paint(...)` (style
     font, weight, tracking), `s.fit(...) * s.hero` for hero text,
     `size * s.k` for secondary text, `s.clock` for anything showing the
     time or date, `s.flipper` for short loops. Every state (no data, no
     permission, first run) must draw something meaningful.
2. **Register** it: add the object to `<category>Designs` in
   `designs/<category>/<Category>Designs.kt`, in gallery order. The first
   design of a collection that fits a size is its default there, and
   Instrument comes before Classic. Changing the order never changes a widget
   already placed: its default was stored when it was placed.
3. **Preview**: nothing to do. The gallery and editor render the catalog
   through `EngineChannel.render`; check the design at every size it lists in
   the gallery and after resizing on a home screen.
4. **Tests**: pure layout or text logic (fitting, word grids, time maths)
   goes in a JVM test, `android/app/src/test/kotlin/com/malickabdullah/tessera/<Category><Name>Test.kt`
   (see `EngineMathTest`). Android framework types (`Canvas`, `Paint`,
   `JSONObject`) are stubs there, so keep the tested logic in plain functions.
5. **Gates**: `dart format --output=none --set-exit-if-changed .`,
   `dart analyze --fatal-infos`, `flutter test`, `flutter build apk --debug`,
   `cd android && ./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug`.
   A new design has no goldens yet: record them (see Visual verification)
   and look at every one before committing.
6. **Document** it: add its row to the Designs table below.

Changes outside a category folder (shared files, one owner at a time):

- **New data**: a `DataSource<T>` in `data/`, exposed lazily on `Data`, a
  `Signal` if something outside a render changes it, and
  `Engine.refresh(context, signal)` from whatever observes the change.
  A permission it needs is an `Access` entry; the design draws a state that
  says so while it is missing.
- **Content shape**: `WidgetContent` (Dart) and `Content` (`data/Content.kt`) carry the countdown date and its start day, extra countdown events and checklist items; the editor's list controls live in `editor/widgets/content_controls.dart`.
- **Content controls** for the user's own content (a city, a note, a date) go
  in `lib/src/features/editor/widgets/content_controls.dart`, one per
  `ContentField`. A design lists the fields it shows in `asks`; the default is
  its category's usual one, and the editor asks for nothing else. Everything
  else on the Dart side (gallery, style controls, toggles, previews) comes from
  the catalog.
- **Style controls** a design has no use for go in its `settled` set, and the
  editor leaves them out. `ControlsTest` changes every control on every design
  and fails when the set differs from what the picture shows.
- **New category**: a `Category` entry, three provider classes in
  `widgets/Providers.kt`, three `Slot`s, `res/xml/widget_<category>_{small,wide,large}.xml`,
  three `<receiver>`s in `AndroidManifest.xml` (`enabled="false"`), a
  description string, the `designs/<category>/` folder with its list, and one
  term in `Registry.designs`.

## Designs

| Category | Design | Sizes | Motion / live parts |
| --- | --- | --- | --- |
| Clock | Flip clock `clock.flip_instrument` (Instrument) | 4×2 | Split-flap cards, the date and your next alarm |
| Clock | Dial clock `clock.dial_instrument` (Instrument) | 2×2 | A printed dial, the minute hand in your colour |
| Clock | Digital `clock.lcd_instrument` (Instrument) | 2×2 | A segment display, hours over minutes |
| Clock | Slide rule `clock.ruler_instrument` (Instrument) | 4×2 | The hour and the minute, read under one cursor |
| Clock | Day dial `clock.day_instrument` (Instrument) | 2×2 | The whole day in one turn, with your city's daylight |
| Clock | World clocks `clock.world_instrument` (Instrument) | 4×2 | Three cities on three dials, dark where it is night |
| Clock | Alarm `clock.alarm_instrument` (Instrument) | 2×2 | When your next alarm rings, and how long is left |
| Clock | Station clock `clock.station_instrument` (Instrument) | 2×2 | Bold bars and hands, the date in a window |
| Clock | Word clock `clock.words_instrument` (Instrument) | 2×2 | The time in words, with a dot for each minute past them |
| Weather | Thermometer `weather.thermometer_instrument` (Instrument) | 2×2 | The temperature now between today's high and low |
| Weather | Week sliders `weather.sliders_instrument` (Instrument) | 4×2 | Each day's low to high on its own slider; wet days run blue and carry a drop |
| Weather | Temperature recorder `weather.recorder_instrument` (Instrument) | 4×2 | The next 24 hours traced on chart paper |
| Weather | Rain gauge `weather.rain_instrument` (Instrument) | 2×2 | How much rain the next 12 hours bring, and when |
| Weather | Wind compass `weather.compass_instrument` (Instrument) | 2×2 | Which way the wind blows and how hard |
| Weather | UV meter `weather.uv_instrument` (Instrument) | 2×2 | How strong the sun is now and until when |
| Weather | Hygrometer `weather.hygrometer_instrument` (Instrument) | 2×2 | How humid it is and what it feels like |
| Weather | Barometer `weather.barometer_instrument` (Instrument) | 2×2 | Air pressure over your city on a barometer dial |
| Weather | Air tuner `weather.tuner_instrument` (Instrument) | 2×2 | The air over your city this hour, on the US or European index |
| Sky | Sun window `sky.window_instrument` (Instrument) | 2×2 4×2 | Where the sun is now and when it next rises or sets |
| Sky | Golden hour `sky.golden_instrument` (Instrument) | 2×2 | When the next golden hour starts and ends |
| Sky | Porthole moon `sky.porthole_instrument` (Instrument) | 2×2 | The moon as it looks from your city |
| Calendar | Tear-off date `calendar.tear_instrument` (Instrument) | 2×2 | Today on the top sheet of a desk pad |
| Calendar | Wall calendar `calendar.wall_instrument` (Instrument) | 2×2 | The whole month, with today marked |
| Calendar | Week board `calendar.board_instrument` (Instrument) | 4×2 | This week with its events marked, and the next ones named |
| Calendar | Next ticket `calendar.ticket_instrument` (Instrument) | 4×2 2×2 | What is next, when, and how long until it starts |
| Calendar | Day ruler `calendar.ruler_instrument` (Instrument) | 4×2 | Today's events along the hours, and what comes next |
| Calendar | Year glass `calendar.glass_instrument` (Instrument) | 2×2 | How much of the year has run through |
| Countdown | Day counter `countdown.counter_instrument` (Instrument) | 2×2 4×2 | The days to your date on a mechanical counter |
| Countdown | Departure board `countdown.board_instrument` (Instrument) | 4×2 | All your dates in order, with the days to each |
| Battery | Battery gauge `battery.gauge_instrument` (Instrument) | 2×2 | A needle from empty to full, the figure under it |
| Battery | Battery cell `battery.cell_instrument` (Instrument) | 2×2 | A battery that fills with your charge |
| Battery | Battery meter `battery.meter_instrument` (Instrument) | 4×2 | A panel meter, with how long the charge will last |
| Battery | Battery recorder `battery.recorder_instrument` (Instrument) | 4×2 | A pen draws your last day of charge |
| Battery | Connected batteries `battery.cells_instrument` (Instrument) | 4×2 | The phone beside your earbuds, watch and other accessories that report a charge |
| Device | Storage rule `device.storage_instrument` (Instrument) | 2×2 | What is free, and what takes the rest |
| Device | Memory module `device.memory_instrument` (Instrument) | 2×2 | How much of the phone's memory is in use |
| Device | Running counter `device.uptime_instrument` (Instrument) | 2×2 | How long since this phone last restarted |
| Device | Switch keys `device.keys_instrument` (Instrument) | 4×2 | Torch on a tap; Wi-Fi, Bluetooth and sound one tap from their controls |
| Device | Flashlight `device.torch_instrument` (Instrument) | 2×2 | Tap the torch to light the phone's flash, tap again to put it out |
| Network | Speed meter `network.speed_instrument` (Instrument) | 2×2 | Data used today on a counter, or your speed on a needle once you switch Live on |
| Network | Data display `network.today_instrument` (Instrument) | 2×2 | Data used hour by hour today, with no permission to grant |
| Network | Data tape `network.month_instrument` (Instrument) | 4×2 | Mobile data since your plan renewed, measured against your limit |
| Network | Wi-Fi fan `network.wifi_instrument` (Instrument) | 2×2 | How strong your Wi-Fi is, without asking where you are |
| Network | Signal pegs `network.signal_instrument` (Instrument) | 2×2 | How strong your mobile signal is |
| Usage | Screen dial `usage.screen_instrument` (Instrument) | 2×2 4×2 | Time on screen today, and when, round a 24-hour dial |
| Usage | App rails `usage.apps_instrument` (Instrument) | 4×2 | The apps that took the most time today |
| Usage | Unlock counter `usage.unlocks_instrument` (Instrument) | 2×2 | How often you have unlocked your phone today |
| Usage | Desk bell `usage.notifications_instrument` (Instrument) | 2×2 | How many notifications today, and how many still wait |
| Usage | Week blocks `usage.week_instrument` (Instrument) | 4×2 | This week's screen time day by day, a block for each hour |
| Habits | Habit switches `habits.switches_instrument` (Instrument) | 4×2 | A switch a day; tap today's when it is done |
| Habits | Habit button `habits.button_instrument` (Instrument) | 2×2 | One press when it is done, and the days in a row |
| Habits | Habit pegboard `habits.pegboard_instrument` (Instrument) | 2×2 4×2 | Weeks of a habit at a glance; tap today's hole when it is done |
| Habits | Water beads `habits.abacus_instrument` (Instrument) | 2×2 | Slide a bead for every glass. Tap the figure to take one back |
| Habits | Pedometer `habits.pedometer_instrument` (Instrument) | 2×2 | Steps so far today. Needs Android 15 |
| Music | Record player `music.record_instrument` (Instrument) | 4×2 | The track that is playing, with play, pause and skip |
| Note | Clipboard `note.clipboard_instrument` (Instrument) | 2×2 4×2 | Your checklist with what is left to do |
| Note | Pinned note `note.sticky_instrument` (Instrument) | 2×2 4×2 | Your note on a pinned sheet of paper |
| Note | Typewriter `note.typewriter_instrument` (Instrument) | 4×2 | A new quotation every day, typed on a fresh sheet |
| Photo | Framed photo `photo.frame_instrument` (Instrument) | 2×2 4×2 4×4 | One of your photos in a frame, changing as often as you like |
| Clock | Dot Matrix `clock.matrix` | 2×2 4×2 4×4 | Hours and minutes in Doto with a drawn dot colon (stacked on 2×2); LED pulse flipper; hourly day track |
| Clock | Bold Stack `clock.stack` | 2×2 4×4 | Stacked hours and minutes; day ruler |
| Clock | Chronograph `clock.dial` | 2×2 4×4 | AnalogClock hands over bitmap dial; date window |
| Clock | Word Clock `clock.words` | 2×2 4×4 | Bitmap letter grid (4×4) or the lit phrase set large over a faint grid (2×2); redrawn by the live ticker each minute |
| Clock | Dual Time `clock.dual` | 4×2 2×2 | Two cities' times; day/night and day bar |
| Clock | Minimal `clock.minimal` | 4×2 2×2 | Time and date, optional seconds; next alarm |
| Battery | Dot Cell `battery.cell` | 2×2 4×2 | Dot battery; charging fill flipper |
| Battery | Ring Gauge `battery.ring` | 2×2 4×4 | 270° gauge, time to full / left; charging glow flipper |
| Battery | Segments `battery.segments` | 4×2 4×4 | 10 segments, temp/health/volts/source, history on 4×4; charging breathe |
| Battery | Big Numeric `battery.numeric` | 2×2 4×2 | Condensed numerals over a solid liquid fill, inked to contrast where the fill covers them; charging ripple |
| Battery | 24h History `battery.history` | 4×2 4×4 | Area chart of sampled history, drain rate |
| Calendar | Month Grid `calendar.month` | 2×2 4×2 4×4 | Month with today ring and per-day event dots; today panel (4×2) or next three events (4×4) |
| Calendar | Agenda `calendar.agenda` | 4×2 4×4 | Events by day with colour chips, times, locations, a NOW line and "+N more" |
| Calendar | Next Up `calendar.next` | 2×2 4×2 | Countdown to the next event, redrawn each minute; 4×2 cycles the following events in a flipper (5 s) |
| Calendar | Dot Date `calendar.matrix` | 2×2 4×2 | 5×7 LED-matrix day number over a dot lattice; next event or up-next list |
| Calendar | Week Strip `calendar.week` | 4×2 4×4 | Seven columns of hour cells lit by busy time, current-hour marker; booked hours and next event on 4×4 |
| Calendar | Year in Dots `calendar.year` | 2×2 4×2 4×4 | A dot per day of the year, today lit, upcoming event days ringed, % elapsed |
| Weather | Conditions `weather.now` | 2×2 4×2 4×4 | Big temperature, drawn glyph, feels-like, next hours; glyph flipper (rain, snow, rays, lightning, fog) |
| Weather | Hourly Curve `weather.hourly` | 4×2 4×4 | 12/24-hour temperature curve over rain-chance bars, high/low marked |
| Weather | Five Days `weather.week` | 4×2 4×4 | Day columns with shared-scale range bars; 7-day rows on 4×4 |
| Weather | Sky `weather.sky` | 2×2 4×2 4×4 | Gradient from condition × dawn/day/dusk/night, stars, rain streaks; glyph flipper |
| Weather | Dot Matrix `weather.matrix` | 2×2 4×2 | 3×5 LED temperature; 24-dot rain-chance track |
| Weather | Sun Arc `weather.sun` | 2×2 4×2 | Sun position on the day's arc, below the horizon at night; redrawn every 10 min |
| Weather | Instruments `weather.gauges` | 4×2 4×4 | Wind compass, UV dial, humidity ring; pressure, gusts, feels-like on 4×4 |
| Countdown | Progress Ring `countdown.ring` | 2×2 4×2 4×4 | Bitmap ring from creation date to target; ring-tip pulse flipper; count-up mode |
| Countdown | Dot Matrix `countdown.matrix` | 2×2 4×2 4×4 | Doto days/hours readout, redrawn hourly; blinking dot-colon flipper on 4×2 |
| Countdown | Day Dots `countdown.dots` | 2×2 4×2 4×4 | One dot per day (scaled past the grid capacity); today's dot breathes |
| Countdown | Boarding Pass `countdown.ticket` | 4×2 4×4 | Ticket with real transparent notches, route line, barcode stub; no motion |
| Countdown | Up Next `countdown.list` | 2×2 4×2 4×4 | Next events soonest first from the countdown plus the editor's event list; 90-day timeline on 4×4 |
| Note | Sticky Note `note.sticky` | 2×2 4×2 4×4 | Grain surface, tape, ruled lines, skewed serif with per-line wobble; no motion |
| Note | Big Quote `note.quote` | 2×2 4×2 4×4 | Serif with hanging quotation mark; no motion |
| Note | Checklist `note.checklist` | 2×2 4×2 4×4 | Editor items with checked state and progress bar; ticked in the app, not on the widget |
| Note | Dot Matrix Message `note.marquee` | 2×2 4×2 4×4 | Text sized to fill the box without breaking words, or paged into ViewFlipper frames (page count bounded by a bitmap budget), 4 s per page |
| Note | Daily Quote `note.daily` | 2×2 4×2 4×4 | Bundled public-domain set (`Quotes.kt`, each cited), one per calendar day, redrawn at midnight |
| Calendar, Weather, Countdown, Note | `*.classic` | 4×2 | The v0.1 tile on the engine |
| Photo | Full Bleed `photo.full` | 2×2 4×2 4×4 | Photo edge to edge or inset, caption on a scrim; optional hourly/daily rotation (live key) |
| Photo | Cutout `photo.shape` | 2×2 4×2 4×4 | Arch, circle, squircle or pebble mask with an accent echo; caption beside it on 4×2 |
| Photo | Polaroid `photo.polaroid` | 2×2 4×2 4×4 | Instant-film prints with a dated chin; 4×2 fans three |
| Photo | Shuffle `photo.shuffle` | 2×2 4×2 4×4 | Stack of prints; the top one cross-fades through the album (flipper, memory-planned) or rotates hourly/daily |
| Photo | Dot Matrix `photo.dots` | 2×2 4×2 4×4 | Photo sampled to an LED grid or 45° halftone in Kotlin |
| Photo | Duotone `photo.duotone` | 2×2 4×2 4×4 | Luminance mapped from the surface colour to the accent; poster caption, grain |
| Sun & Moon | Moon Phase `sky.moon` | 2×2 4×2 4×4 | Shaded disc with soft terminator and earthshine; next full/new; week strip on 4×4; redrawn every 2 h |
| Sun & Moon | Sun Arc `sky.arc` | 4×2 2×2 | Today's altitude curve, sun marker moves every 10 min; sunrise/noon/sunset |
| Sun & Moon | Sky Clock `sky.dial` | 2×2 4×4 | 24h dial coloured night/blue/golden/day, sun marker and time every minute; moon phase |
| Sun & Moon | Golden Hour `sky.golden` | 4×2 4×4 | Next golden hour; day timeline with a now marker every 5 min; blue/golden windows |
| Sun & Moon | Day Length `sky.year` | 4×2 4×4 | Year curve of daylight, today marked daily; change vs yesterday; longest/shortest day |
| Device | System `device.system` | 4×2 4×4 | Battery, storage, memory segment gauges; network/disk/RAM/health on 4×4; charging breathe |
| Device | Storage `device.storage` | 2×2 4×2 | 10×10 dot field (2×2) or 24-segment bar (4×2); redrawn per 0.2 GB change |
| Device | Memory `device.memory` | 2×2 4×2 | RAM ring with low-memory threshold notch; redrawn per 2% change |
| Device | Network `device.network` | 2×2 4×2 | Transport, Wi-Fi arcs from RSSI, internet reachability, metered, bandwidth estimates |
| Device | Uptime `device.uptime` | 2×2 4×2 | Time since boot, boot timestamp (a boot/hours column on 4×2), day strip; redrawn when the shown value changes |
