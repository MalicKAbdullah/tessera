# Instrument

Instrument is Tessera's default widget collection. Each widget is a real
object, such as a flip clock, a gauge, a thermometer or a record player, in
warm neutrals with one accent colour the user picked. This page is what you
need to add a widget to it. The engine underneath is described in
[ARCHITECTURE.md](ARCHITECTURE.md).

## Add a widget

1. Create an `object` extending `InstrumentDesign` in
   `designs/<category>/<Category>Instrument.kt`:

   ```kotlin
   object BatteryGaugeInstrument : InstrumentDesign() {
       override val id = "battery.gauge_instrument"   // stored per widget, never changes
       override val category = Category.BATTERY
       override val name = "Battery gauge"
       override val blurb = "A needle from empty to full, the figure under it."
       override val sizes = listOf(SizeClass.SMALL)
       override val options = listOf(Extra.label)
       override val signals = setOf(Signal.BATTERY)

       override fun liveKey(scene: SceneInputs) = "${scene.data.battery.level}"

       override fun InstrumentKit.draw() {
           disc(midX, midY, min(w, h) / 2f - InstrumentKit.EDGE)
           ...
       }
   }
   ```

2. Add it to the list in `designs/<category>/<Category>Designs.kt`. The first
   Instrument design that fits a slot is what a new widget there shows.
3. Record its snapshots and look at every one (see Tests).
4. If it is the first design in its slot, redraw the widget picker's pictures
   (see Tests).
5. Add its row to the Designs table in ARCHITECTURE.md.

Nothing else is needed. The gallery, the editor, the theme choice, the accent,
fonts, sizes, the provider and its slot all follow from the list.

## Rules

- **An object, not a chart.** The value is shown by the part of the object
  that would move: a needle, a level, a switch, a sheet of paper.
- **One accent.** The user's colour marks the one part to look at. Everything
  else is a neutral of `InstrumentPalette`. The accent never changes to warn.
  Water is the only other colour, and it only means rain.
- **Colour is never the only sign.** A wet day is blue and has a drop.
- **Secondary lines can be switched off.** Each is an `Extra`, on by default,
  with one name wherever it appears. The layout closes up without it, and the
  live key leaves it out. The main value has no switch.
- **Text is measured, never assumed.** `text`, `mid` and `paragraph` apply the
  user's font, weight, size and spacing, and shrink to the room they are given.
- **The main figure has a share of its room.** Set it with
  `role = TextRole.FIGURE` (`figure`, `reading` and the counter wheels do). It
  is fitted to its room, then set at 88% of that size in the middle of the room,
  so lay the rest out as if it filled it. A figure at or under 28 dp at the
  usual text size keeps its full size, and none is brought below that. Numbers
  on a scale and secondary lines are plain text.
- **Never a cut value.** `InstrumentDesign` lays a widget out before it draws
  it. If a string is cut, meets another or leaves the tile, it leaves out as few
  extras as will do, the last in `options` first, and then sets the main value
  in smaller type and at last draws a smaller object. List a design's extras in order of importance.
- **One row is a layout of its own.** A widget can be resized to one launcher
  row (`oneRow`). An object that is not clean at that height is dropped: draw
  `reading`, the main figure large over at most one short line. A drawing stays
  only where it is the reading, as on a clock, or stands beside the figure.
  Buttons stay large enough to press.
- **Only names end in an ellipsis.** An event, a track or a note can be any
  length, so its text is set with `role = TextRole.NAME`. Lettering that is not
  there to be read is `TextRole.TEXTURE`.
- **Truth only.** Missing data has its own state: `notice(name, what is
  missing, what a tap does)`. No sample numbers, and no old value dressed as
  current. A tap on a notice opens the widget's editor, where its access or
  content is the first section.
- **No endless motion.** A widget changes when its data changes.
- **No middle dots or bullets** as separators in text a user can see.

## The kit

`InstrumentKit` draws in design units on `c`: a 2×2 tile is about 300 units
high, and `w` × `h` is the tile in units. A resized widget has more or fewer
units, never larger margins, so derive positions from `w`, `h`, `midX` and
`midY`. `s` is the scene: data, time, options.

| Function | Draws |
| --- | --- |
| `card()` | The panel an object sits on when it is not the whole face |
| `face(rect)`, `disc(x, y, r)` | A raised object with the shared corner, shadow and lit edge |
| `flat`, `ring`, `dot`, `line`, `arc`, `path` | Flat marks |
| `tick`, `scale` | Marks of a scale, long and short |
| `needle`, `pivot` | The one pointer and its hub |
| `numeral` | A number printed on a scale |
| `drop` | Water |
| `text`, `mid`, `paragraph` | One line on a baseline, one line centred, wrapped text |
| `figureShapes` | A main figure made of shapes, at the size type would get |
| `turned` | Lettering along a dial, where the layout check can follow it |
| `fit`, `width`, `capHeight`, `type` | Measuring at the user's type |
| `time` | A time on the user's clock |
| `reading` | The one-row layout: a figure, its unit and one line, on the card or in a `room` of it |
| `joined` | The extras the user keeps, as that one line |
| `notice` | The whole tile when there is nothing true to draw |
| `tap(rect, action, label)` | A part of the tile with its own tap, through `WidgetAction` |

Colours: `ink`, `soft`, `palette.mute`, `palette.well`, `palette.face`,
`palette.solid` with `palette.onSolid`, and `knobColor` for what the hand
moves. `accent` is the user's colour, darkened on a light tile until it reads
there; `accentPrint` is the darker one lettering needs on a light face; `onAccent` is print on it.

Shared pieces outside the kit: `designs/PhoneParts.kt` (counter wheels, the
resting state of an object with no data), `designs/Spans.kt` (lengths of time in
words) and `designs/habits/HabitKit.kt` (the habit a widget follows).

The accents offered first are `AccentColour` (`engine/Colours.kt`). The
gallery sets the accent of the whole collection (`engine/AccentChoice.kt`):
widgets that wear the last choice take the new one, and a widget given its own
in the editor keeps it.

The editor's weight slider steps through the weights a family ships
(`engine/FontTable.kt`), and a sentence takes its place for a family with one.
Each face must be heavier than the one before it.

## Data and what a redraw costs

- Read through `s.data` (`data/Data.kt`): each source is read once per draw and
  only if a design asks. Add a source as a `DataSource` and a lazy field there,
  and fixed values for it in `visual/Fixtures.kt`.
- What the user gave a widget (city, note, countdown, photos) is that widget's
  own; one with no city shows the app's place. Times, dates, week starts and
  measures are worded through the scene (`engine/Formats.kt`), and a design
  lists the ones it shows in `formats`. A city carries its time zone: sun times are told on the city's clock
  (`InstrumentSun`), and a city without a zone, or with one this phone does not know, says so.
  `s.data.content`, `s.data.photos`, `s.data.weather` and
  `s.data.skyPlace` are already those of the widget being drawn. In
  `data/Data.kt` a reading that is the same for every widget is `by shared`,
  one that depends on `content` is `by lazy`. A category that asks the user
  for something is listed in `ContentKind` (`data/ContentStore.kt` and
  `widget_content.dart`). A design that shows other fields than its category's
  usual one names them in `asks`, so the editor asks for exactly those.
- `liveKey` returns what the picture shows, rounded as it is shown. The widget
  is redrawn only when it changes, checked about once a minute while the
  screen is on. Never put a raw number in it that changes faster than the
  picture does.
- `signals` names data that something outside the ticker can change. An option
  that needs one more names it in `Toggle.Switch.signal`, so the widget is
  redrawn on it only while the option is on.
- `cadence = Cadence.MINUTE` is for designs that draw the time. It turns the
  ticker into an exact alarm on the minute. A TextClock is not an option: from
  Android 12 launchers show it in the system font whatever the user picked.
- History that Android does not keep (battery level, data used) is recorded by
  `engine/Recorders.kt` while a widget that shows it is placed. A new widget
  therefore starts empty and says since when it has counted.
- Something the user must allow is an entry in `engine/Access.kt`, named in the
  design's `access` or an option's `access`. The editor explains it and asks.

### Live updates

A design whose `options` contain `liveToggle` can be redrawn every two seconds
by `engine/LiveService.kt` once the user switches Live on. It is a foreground
service, because only a running process hears the screen turn on and off. It is
off by default, its notification has a Turn off button, and it stops when the
last such widget goes. While the screen is off or locked no timer is pending.

- Measure in the service, publish through a `DataSource` that is null whenever
  nothing measures, and draw a figure that needs no service in that case.
- A tick sends one bitmap for the current orientation and theme in a full
  `updateAppWidget`. Partial updates must not carry images: the system keeps
  every one of them until the next full update, and Android 17 counts them.
- Use it only for figures that are worthless a minute later.

### Bitmaps

A widget's bitmaps, over every size and both themes, must stay under
6 × screen width × height bytes; `Renderer` divides that. Android 17 throws
above it. A design draws no bitmaps of its own.

## Tests

From `android/`:

```sh
# Rules every Instrument design keeps, for each one in the registry: nothing
# clips or collides and only names are cut, for any font, weight, size, spacing and box, with the
# extras on and off, and every string reads in every accent on both tiles. In one
# row and just above it the main figure is large and no drawing meets a string.
./gradlew :app:testDebugUnitTest --tests '*InstrumentTest'

# Snapshots: record, then look at every new picture.
./gradlew :app:recordRoborazziDebug --tests '*WidgetScreenshotTest*' --tests '*InstrumentTest'
./gradlew :app:verifyRoborazziDebug

# Every category on a sheet, and the small Instrument widgets on instrument.png.
./gradlew :app:testDebugUnitTest --tests '*ContactSheetTest' -Ptessera.sheets=/some/dir

# The widget picker's pictures: one per filled slot from its default design,
# named in the slot's provider xml. Without the property the test fails unless
# exactly the filled slots have one.
./gradlew :app:testDebugUnitTest --tests '*PickerImagesTest' -Ptessera.previews
```

`Shots.states` lists the data states of a category and `FixedData` what each
holds. A `_bare` snapshot has every extra off. `src/test/snapshots/instrument/`
has each design in both themes, three fonts, three accents and the smallest
and largest text, and `instrument/row/` each design in one launcher row: with
its extras, without them on the dark tile, and in the last of its data states.
In the app, `flutter test`.
