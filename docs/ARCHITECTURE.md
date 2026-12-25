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
| `WidgetSizes.kt` | `WidgetSizes`: the boxes a launcher lays a widget out in. `WidgetTap`: the per-widget tap intent. |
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
   for another box would drift away from its TextClocks. It re-renders on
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
   One Light designs that follow the phone's theme are drawn twice, sharing
   the budget, and the launcher shows the bitmap for its own theme
   (`RemoteViews.setIcon`, Android 12+); see [one-light.md](one-light.md).
4. Overlays the design declared are added as nested RemoteViews in
   `widget_frame.xml`'s overlay container, positioned by padding in px.
   Each overlay fills the frame, so each carries the widget's tap as well as
   the root.

### Overlays: what makes widgets live without waking the phone

Android widgets cannot run code per frame. Tessera uses only what RemoteViews
supports natively:

| Overlay | Used for | Cost |
| --- | --- | --- |
| `Scene.textClock` → `TextClock` | Every time and date string. Minute-accurate (second-accurate for `ss`) with no alarms: the launcher ticks it. | None |
| `Scene.analogHands` → `AnalogClock` | Analog hands over a bitmap dial. Hand tint is remotable from API 31; earlier, light or dark prebuilt hands are chosen by luminance. | None |
| `Scene.flipper` → `ViewFlipper` (autoStart) | Short loops: LED pulse, charging fill, gauge glow, ripple. Frames are small bitmaps of just the moving region. | Runs only while the home screen is visible |

**TextClock and fonts.** RemoteViews cannot pass a `Typeface`, so each font
face has its own TextClock layout (`tc_<face>.xml`, and `tcc_<face>.xml` with
all caps), generated by `tool/gen_font_layouts.sh` together with
`FontTable.kt`. Size (`COMPLEX_UNIT_DIP`), colour, gravity, padding, format
and time zone are set remotely. Letter spacing is not remotable, so the
spacing control affects bitmap text only.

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
| **Weather** (WorkManager, 60 min, network; scheduled only while a placed widget shows the forecast) | Fetches Open-Meteo for every city a placed widget shows, one cached forecast per city, then redraws `Signal.WEATHER` designs. For the cities of widgets with `Signal.AIR` the same worker fetches the air quality forecast (`data/Air.kt`). Also runs when a city is chosen, when the app opens, and from the live ticker and 15-minute refresh whenever a weather widget is placed and a city's cache is stale (>30 min or an older `CACHE_VERSION`). A failed fetch (network, non-200, unparseable body) retries, keeps the last good forecast and does not hold up the other cities. |
| **Calendar changes** (WorkManager content-URI trigger on `CalendarContract.CONTENT_URI`) | Runs a few seconds after any event is added, edited or removed, even with the app closed; redraws `Signal.CALENDAR` designs and re-arms itself (triggers are one-shot). Armed only while READ_CALENDAR is granted. |
| **Live service** (`LiveService`, 2 s, foreground service) | Runs only while a placed widget has the Live option on, and ticks only while the screen is on and unlocked; see [one-light.md](one-light.md). |
| **App foreground** (`MainActivity.onResume`) | Redraws everything; a runtime battery receiver redraws on every level/plug change while the app is open. |
| **System events** (`SystemEventsReceiver`) | Boot, package update, time set, time zone and locale changes run `Engine.restore` on a worker thread (`goAsync`): enable slots, schedule the jobs, redraw every widget and re-arm the ticker, without the app being opened. |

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
PyEphem references in `AstronomyTest`. `SkyPlaceSource` uses the weather
city; before one is set, sky designs draw "set a place". Tessera declares no
location permission. Device data (`data/Device.kt`) uses only permission-free APIs:
`StatFs` on the data partition, `ActivityManager.MemoryInfo`,
`SystemClock.elapsedRealtime`, and `NetworkCapabilities` (normal
`ACCESS_NETWORK_STATE`; Wi-Fi RSSI from API 29). Both categories refresh
through their live keys on the existing ticker.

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

What the user gives a widget (a city, a note or checklist, a countdown, photos)
belongs to that placed widget. `ContentStore` keeps one vault document per
owner: `contents/<widget id>`, or `contents/draft.<kind>` for the next widget
of a `ContentKind`, filled in before it is placed. `Data.of(content)` gives each
widget its own view while the phone's readings are shared across a pass.

- The editor's `contentProvider` is keyed by what is being edited. A placed
  widget is saved shortly after each edit; content chosen in the launcher's
  configure step travels with `finishConfigure`, and a pinned widget's with
  the pin callback, which also empties the draft.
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
same designs by `PickerImagesTest` (see [one-light.md](one-light.md)).

`EngineChannel.render` builds the exact `RemoteViews` the launcher receives,
inflates it with `RemoteViews.apply`, attaches it off-screen (TextClock and
AnalogClock only read the time once attached), draws the view tree and returns
a PNG. The gallery, editor, pin dialog (`EXTRA_APPWIDGET_PREVIEW`) and home
screen therefore show the same pixels.

### Placing and binding

- **From the app:** `pin` calls `requestPinAppWidget` on the slot for the
  chosen size with a mutable callback to `PinReceiver`, which binds the new id
  to the design and style.
- **From the launcher picker:** providers declare `ConfigureActivity` with
  `reconfigurable`, so the configure screen opens as the widget is added and
  again from the launcher's long-press menu. It is the Flutter gallery
  filtered to the slot.
- **Changing the design** of a placed widget: its editor's "Change design"
  opens the same filtered gallery (`/widget/<id>/designs`) and binds the
  design tapped.
- **Editing a placed widget:** tapping a widget fires `WidgetTap`'s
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
`core_theme`, `core_ui` and `core_update`, pinned by commit in `pubspec.yaml`.
The widgets are the user's content and keep their own faces and colours.

| Piece | Where | Role |
| --- | --- | --- |
| Theme | `theme.dart` | `AppTheme.build` with `AppAccents.tessera`: the suite's neutrals, Mona Sans type and component themes, in Tessera's lime (`#4F7300` ink on light surfaces, `#D4FF3A` on dark). Widgets read colours from `SuiteColors.of(context)`. |
| Tokens | `design/tokens.dart` | `Gap` and `Radii` on `AppSpacing`; `stageColors`, the wallpaper stand-in behind previews; `Motion`, durations and curves from `AppMotion` plus the press and stage springs and `Motion.reduced`. |
| Motion | `motion/motion.dart` | `Pressable` (spring press to 0.97 + selection haptic), `Entrance` (staggered rise and fade), `SpringResponse` (stage spring on each edit). |
| Appearance | `features/settings/` | `AppearanceController` is loaded before `runApp` and bound to `themeMode`; Settings offers System, Light and Dark first. On resume the stored choice is re-read, since the launcher's configure screen runs a second engine. |
| Updates | `features/settings/settings_providers.dart` | `GithubUpdateService` for this repo; the gallery shows `UpdateBanner` for a newer release (installs need `REQUEST_INSTALL_PACKAGES`), and Settings has "Check on open" and "Check now". |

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
| `WidgetScreenshotTest` | One test per category; records or compares each shot as a golden under `android/app/src/test/snapshots/<category>/` (stored at half resolution). Also fails if a TextClock's text is wider or taller than its box. |
| `ContactSheetTest` | Writes one PNG per category (rows: design × size, columns: theme × state) when given a folder. |

**Themes.** A design's shipped defaults are used for the theme they belong to
(light or dark surface); for the other theme the colours are swapped to the
brand palette (dark: `#F2F3F5` on `#0B0C0E` with lime `#D4FF3A`; light:
`#16171A` on `#F2F3F5` with `#2F6BFF`), keeping font, surface kind and
toggles.

**Overlays in screenshots.** TextClock, AnalogClock and ViewFlipper only
draw inside a launcher, so the test composites them into the bitmap: a
TextClock's fixed time is formatted with its own pattern and drawn in its
face, size, colour and gravity using `includeFontPadding=false` line metrics;
analog hands point at 09:41; a flipper shows its first frame. Real TextClock
glyph placement can differ from this by a pixel or so.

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
`res/font/`, add it to `tool/gen_font_layouts.sh`, run the script.

Doto's colon and full stop are crosses of dots that read as "‡" and "+";
dot-matrix designs draw text containing them with `DotText`, and a live
clock splits into hour and minute TextClocks around a drawn colon.

## Taps inside a widget

A design marks a rectangle with `LightKit.tap`; `Renderer` lays a clickable
view over it, above the widget's own tap, and `WidgetAction` carries the action
out. Android lets an app switch the torch and control a media session, but not
toggle Wi-Fi or Bluetooth, so those zones open the system's control.

## Designs are self-contained per category

```
designs/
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

New designs belong to the One Light collection and follow
[one-light.md](one-light.md). The steps below apply to both collections;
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
     no TextClock covers.
   - `motion`: one sentence if it uses `s.flipper`; shown in the gallery.
   - `draw(s: Scene)`: draw in dp inside `s.box`. Use `s.paint(...)` (style
     font, weight, tracking), `s.fit(...) * s.hero` for hero text,
     `size * s.k` for secondary text, `s.textClock` for anything showing the
     time or date, `s.flipper` for short loops. Every state (no data, no
     permission, first run) must draw something meaningful.
2. **Register** it: add the object to `<category>Designs` in
   `designs/<category>/<Category>Designs.kt`, in gallery order. The first
   design of a collection that fits a size is its default there, and One
   Light comes before Classic. Changing the order never changes a widget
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
- **Content controls** for a category's user content (a city, a note, a
  date) go in `lib/src/features/editor/widgets/content_controls.dart`: one
  arm in the `contentControls` switch returning the category's widgets, each
  a `Section` built from the shared controls in `controls.dart`. The editor
  places them above the style controls. Everything else on the Dart side
  (gallery, style controls, toggles, previews) comes from the catalog.
- **New category**: a `Category` entry, three provider classes in
  `widgets/Providers.kt`, three `Slot`s, `res/xml/widget_<category>_{small,wide,large}.xml`,
  three `<receiver>`s in `AndroidManifest.xml` (`enabled="false"`), a
  description string, the `designs/<category>/` folder with its list, and one
  term in `Registry.designs`.

## Designs

| Category | Design | Sizes | Motion / live parts |
| --- | --- | --- | --- |
| Clock | Clock `clock.light` (One Light) | 2×2 4×2 | Bitmap digits in the chosen font, redrawn as the minute turns |
| Battery | Battery `battery.light` (One Light) | 2×2 | Light as high as the level; time to full or empty |
| Weather | Weather now `weather.light` (One Light) | 2×2 | Sun or tonight's moon behind the weather; next change |
| Network | Network speed `network.speed` (One Light) | 2×2 | Data used today by hour; speed every 2 s with Live on |
| Clock | Eclipse `clock.eclipse` (One Light) | 2×2 | Light breaking round a dark disc at the hour; minute hand |
| Clock | Hands `clock.hands` (One Light) | 2×2 | Analog face, lit minute |
| Clock | Words `clock.spoken` (One Light) | 2×2 | The time said to the nearest five minutes |
| Clock | World clock `clock.world` (One Light) | 4×2 | Three chosen cities, discs lit by their sun's height |
| Clock | Alarm `clock.alarm` (One Light) | 2×2 | Next alarm, time left on a one-day half dial |
| Calendar | Date `calendar.date` (One Light) | 2×2 | Day number, weekday, month, week |
| Calendar | Month `calendar.month_light` (One Light) | 2×2 | Month grid, today lit |
| Calendar | Next event `calendar.next_light` (One Light) | 4×2 | The hour before the next event, then its progress |
| Calendar | Agenda `calendar.agenda_light` (One Light) | 4×2 | Next events down a rail |
| Calendar | Week `calendar.week_light` (One Light) | 4×2 | Seven days, marks for events from today on |
| Calendar | Year `calendar.year_light` (One Light) | 4×2 | A dot per day of the year |
| Countdown | Countdown `countdown.light` (One Light) | 2×2 | Disc waxing towards the date |
| Countdown | Countdowns `countdown.list_light` (One Light) | 4×2 | Every date, soonest first |
| Note | Note `note.light` (One Light) | 2×2 | The user's note, large |
| Note | Tasks `note.tasks_light` (One Light) | 2×2 | Checklist and how many are done |
| Note | Quote `note.quote_light` (One Light) | 4×2 | Daily public-domain quotation |
| Weather | Rain `weather.rain_light` (One Light) | 2×2 | 12 hours of precipitation, when it starts or ends |
| Weather | Temperature today `weather.today_light` (One Light) | 4×2 | Hourly curve from midnight to midnight |
| Weather | This week `weather.week_light` (One Light) | 4×2 | Days with low-to-high bars |
| Weather | Wind `weather.wind_light` (One Light) | 2×2 | Speed, direction, gusts |
| Weather | UV index `weather.uv_light` (One Light) | 2×2 | Dial and until when the band lasts |
| Weather | Air quality `weather.air_light` (One Light) | 2×2 | US or European index this hour |
| Weather | Humidity `weather.humidity_light` (One Light) | 2×2 | Humidity and feels-like |
| Sun & Moon | Moon `sky.moon_light` (One Light) | 2×2 | Phase as seen from the city |
| Sun & Moon | Daylight `sky.daylight_light` (One Light) | 2×2 | Sun on today's path, light left |
| Sun & Moon | Golden hour `sky.golden_light` (One Light) | 2×2 | Next golden hour, start to end |
| Battery | Battery day `battery.day_light` (One Light) | 4×2 | The last day's level as a curve, with when it was full and how long it lasts |
| Battery | Batteries `battery.all_light` (One Light) | 4×2 | Phone, Bluetooth devices with the Battery Service and input devices that report a level |
| Network | Wi-Fi `network.wifi_light` (One Light) | 2×2 | Signal arcs in words, with band and link speed |
| Network | Data today `network.today_light` (One Light) | 2×2 | Mobile or all data by hour |
| Network | Data this month `network.month_light` (One Light) | 4×2 | Mobile data since a chosen day, against an optional limit; needs usage access |
| Device | Storage `device.storage_light`, Memory `device.memory_light`, Uptime `device.uptime_light` (One Light) | 2×2 | Space, RAM and days since restart; storage shares need usage access |
| Device | Switches `device.switches_light` (One Light) | 4×2 | Torch switches in place; Wi-Fi, Bluetooth and sound open the system control |
| Usage | Screen time `usage.screen_light` (One Light) | 2×2 4×2 | Today against an optional goal, or by hour with the top apps; needs usage access |
| Usage | Top apps `usage.apps_light`, Unlocks `usage.unlocks_light`, Screen time week `usage.week_light` (One Light) | 2×2 2×2 4×2 | Read from Android's usage log; needs usage access |
| Usage | Notifications `usage.notifications_light` (One Light) | 2×2 | Arrivals counted while placed; needs notification access |
| Music | Music `music.light` (One Light) | 2×2 4×2 | The playing session with play, pause and skip; position while paused or Live |
| Habits | Habit `habits.habit_light`, Water `habits.water_light` (One Light) | 2×2 4×2, 2×2 | Ticked by tapping the widget |
| Habits | Steps `habits.steps_light` (One Light) | 2×2 | Health Connect, Android 15 and up |
| Photo | Photo `photo.light` (One Light) | 2×2 4×2 4×4 | The chosen photo with a caption |
| Clock | Dot Matrix `clock.matrix` | 2×2 4×2 4×4 | Hour and minute TextClocks in Doto with a drawn dot colon (stacked on 2×2); LED pulse flipper; hourly day track |
| Clock | Bold Stack `clock.stack` | 2×2 4×4 | Stacked TextClocks; hourly ruler |
| Clock | Chronograph `clock.dial` | 2×2 4×4 | AnalogClock hands over bitmap dial; TextClock date window |
| Clock | Word Clock `clock.words` | 2×2 4×4 | Bitmap letter grid (4×4) or the lit phrase set large over a faint grid (2×2); redrawn by the live ticker each minute |
| Clock | Dual Time `clock.dual` | 4×2 2×2 | Two zoned TextClocks; hourly day/night and day bar |
| Clock | Minimal `clock.minimal` | 4×2 2×2 | TextClock time/date, optional seconds; next alarm |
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
| Sun & Moon | Sky Clock `sky.dial` | 2×2 4×4 | 24h dial coloured night/blue/golden/day, sun marker every 5 min; TextClock time; moon phase |
| Sun & Moon | Golden Hour `sky.golden` | 4×2 4×4 | Next golden hour; day timeline with a now marker every 5 min; blue/golden windows |
| Sun & Moon | Day Length `sky.year` | 4×2 4×4 | Year curve of daylight, today marked daily; change vs yesterday; longest/shortest day |
| Device | System `device.system` | 4×2 4×4 | Battery, storage, memory segment gauges; network/disk/RAM/health on 4×4; charging breathe |
| Device | Storage `device.storage` | 2×2 4×2 | 10×10 dot field (2×2) or 24-segment bar (4×2); redrawn per 0.2 GB change |
| Device | Memory `device.memory` | 2×2 4×2 | RAM ring with low-memory threshold notch; redrawn per 2% change |
| Device | Network `device.network` | 2×2 4×2 | Transport, Wi-Fi arcs from RSSI, internet reachability, metered, bandwidth estimates |
| Device | Uptime `device.uptime` | 2×2 4×2 | Time since boot, boot timestamp (a boot/hours column on 4×2), day strip; redrawn when the shown value changes |
