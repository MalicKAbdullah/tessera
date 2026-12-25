# One Light

One Light is Tessera's default widget collection: a dark or light tile, plain
type, and one light in the colour the user picked. This file is what you need
to add a widget to it. The engine underneath is described in
[ARCHITECTURE.md](ARCHITECTURE.md).

## Add a widget

1. Create `designs/<category>/<Name>.kt` with an `object` extending
   `LightDesign`:

   ```kotlin
   object StorageLight : LightDesign() {
       override val id = "device.storage_light"      // stored per widget, never changes
       override val category = Category.DEVICE
       override val name = "Storage"
       override val blurb = "How much room is left on this phone."
       override val sizes = listOf(SizeClass.SMALL)

       override fun liveKey(scene: SceneInputs) = DeviceKit.storageKey(scene)

       override fun LightKit.draw() {
           val storage = s.data.storage
           val room = picture()
           track(room.left, room.right, room.centerY(), storage.usedFraction)
           label("Storage")
           val (free, unit) = DeviceKit.bytesParts(storage.freeBytes)
           value(free, unit, "free")
       }
   }
   ```

2. Add it to the list in `designs/<category>/<Category>Designs.kt`. The first
   One Light design that fits a slot is what a new widget there shows.
3. Record its snapshots and look at every one (see Tests).
4. Add its row to the Designs table in ARCHITECTURE.md.

5. If it is the first design in its slot, redraw the pictures Android 14 and
   older show in the widget picker (see Tests).

Nothing else is needed. The gallery, the editor, the theme choice, the light
colour, fonts, sizes, the provider and its slot all follow from the list.
`LightDesign` supplies the defaults and the Theme option; `options` holds the
design's own. Every category has providers at all three sizes.

## Rules

- **One light per widget.** Exactly one thing glows: now, the value, or the
  one thing to look at. Everything else is `ink`, `soft`, `line` or `mute`.
  Never add a second colour, and never change the user's colour to warn.
- **Every widget names itself** with `label(...)`, except a clock, whose time
  says what it is.
- **The page is three bands**: label, one picture, value or foot. Text sits on
  the margins; the picture lives in `picture()`. Only fills and waves that
  mean "the whole tile" may run to the edge.
- **Text is measured, never assumed.** Use `label`, `value`, `foot`, `text`
  and `notice`. They apply the user's font, weight, size and spacing, shrink
  to fit, and shorten only then. Never call `canvas.drawText`.
- **Truth only.** Missing data has its own state: `notice(name, what is
  missing, what a tap does)`. No sample numbers, no last value dressed as
  current. A tap on a widget opens its editor, where its access or content is
  the first section.
- **No endless motion.** The home screen is still. A widget changes when its
  data changes.
- **No middle dots or bullets** as separators in any text a user can see.

## The kit

`LightKit` draws in design units on `c`: a 2×2 tile is about 300 units high,
as in the approved artwork, and `w` × `h` is the tile in units. A resized
widget has more or fewer units, never larger margins, so derive positions from
`w`, `h`, `midX`, `right` and `picture()`. `wide` says whether to use the 4×2
layout. `s` is the scene: data, time, options.

| Function | Draws |
| --- | --- |
| `label(name, state)` | Top line: the name, and a short state on the right |
| `value(number, unit, note, size, before, brief)` | Bottom line: the one number; `before` is a word ahead of it, `brief` a shorter note for when there is no room |
| `foot(lead, tail)` | Bottom line as text; `lead` may be a list from longest to shortest |
| `notice(name, message, action)` | The whole tile when there is nothing true to draw |
| `text(...)` | Any other single line; needs its `maxWidth` |
| `picture(bottomSize, label)` | The free band, for the user's font and size; may be empty in a one-row widget |
| `scaleIn(room, artHeight, artWidth)` | Scale for a picture drawn at the artwork's size |
| `glow(x, y, r, a, sx, sy)` | The light falling off, at the user's glow setting; smooth at any size |
| `head(x, y)` | The lit point |
| `disc`, `moon`, `cloud` | Solid lit bodies |
| `ring`, `track`, `bars` | Gauges and charts |
| `curve`, `under`, `stroke`, `fill`, `ramp`, `line`, `dot` | Lines, areas, gradients |
| `clip`, `aroundText` | Clipping; lines that break around the text already set |
| `tap(rect, action, label)` | A part of the tile with its own tap, through `WidgetAction` |
| `paragraph`, `entry` (`Paragraph.kt`) | Text over several lines; a title shortened at a word |
| `art` (`Art.kt`), `icon` (`Icons.kt`) | A picture scaled into its room; small line icons |

Colours: `ink`, `soft`, `palette.line`, `palette.mute`, `palette.shade` for
neutrals; `tone.core` for lit lines, `tone.head` for lit points, `tone.glow`
only for falloff, `tone.on` for a mark on a lit disc. On a light tile
`tone.core` is the user's colour darkened until it reads against white.

**Glow.** `style.glow` is the user's: 0 none, 1 as designed (the default), 2
strongest. Only `glow()` reads it, and `head`, `bars`, `cloud`, `ring` and
`track` glow through it. Below 1 the light dims; above 1 it reaches further
without getting brighter behind text. So:

- Draw every falloff with `glow()`, never with a gradient of your own, or the
  setting misses it. A fill that shows a value is not a falloff and stays.
- The picture must say the same thing with no glow at all: the lit line or
  point carries the meaning.
- What the light falls on, such as numbers near it, is lit over a distance
  multiplied by `reach`.
- At the strongest glow text keeps 3:1 against what is behind it, in all ten
  colours on both tiles. Text a design sets fainter than that on purpose loses
  at most a tenth (`LightTest.textReadsOverTheStrongestGlow`).

The gallery sets the light colour and the glow of the whole collection. Both
follow one rule (`engine/LightChoice.kt`): widgets that wear the last choice
take the new one, a widget given its own in the editor keeps it.

**Weight.** The editor's slider steps through the weights a family ships
(`engine/FontTable.kt`) and is replaced by a sentence for a family with one.
Each face offered must be heavier than the one before it, which `LightTest`
checks.

Sizes: margin 26, label and notes 19, value 62, line 4, head 7. Units are 0.5
to 0.72 dp. Small text is set 200 heavier than the user's weight.

## Data and what a redraw costs

- Read through `s.data` (`data/Data.kt`): each source is read once per draw and
  only if a design asks. Add a source as a `DataSource` and a lazy field there,
  and fixed values for it in `visual/Fixtures.kt`.
- What the user gave a widget (city, note, countdown, photos) is that widget's
  own. `s.data.content`, `s.data.photos`, `s.data.weather` and
  `s.data.skyPlace` are already those of the widget being drawn. In
  `data/Data.kt` a reading that is the same for every widget is `by shared`,
  one that depends on `content` is `by lazy`. A category that asks the user
  for something is listed in `ContentKind` (`data/ContentStore.kt`, and
  `widget_content.dart` for what the editor asks first).
- `liveKey` returns what the picture shows, rounded as it is shown. The widget
  is redrawn only when it changes, checked about once a minute while the
  screen is on. Never put a raw number in it that changes faster than the
  picture does.
- `signals` names data that something outside the ticker can change.
- `cadence = Cadence.MINUTE` is for designs that draw the time. It turns the
  ticker into an exact alarm on the minute. A TextClock is not an option: from
  Android 12 launchers show it in the system font whatever the user picked.
- History that Android does not keep (battery level, data used) is recorded by
  `engine/Recorders.kt` while a widget that shows it is placed. A new widget
  therefore starts empty and says since when it has counted.
- Something the user must allow is an entry in `engine/Access.kt`, named in the
  design's `access` or an option's `access`. The editor explains it and asks.
  Add the permission to the manifest with the design that needs it.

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
# Rules every One Light design keeps, for each one in the registry:
# no text clips or collides for any font, weight, size and spacing at any box.
./gradlew :app:testDebugUnitTest --tests '*LightTest'

# Snapshots: record, then look at every new picture.
./gradlew :app:recordRoborazziDebug --tests '*WidgetScreenshotTest*' --tests '*LightTest'
./gradlew :app:verifyRoborazziDebug

# All One Light widgets in all states on one sheet, one-light.png.
./gradlew :app:testDebugUnitTest --tests '*ContactSheetTest' -Ptessera.sheets=/some/dir
```

```sh
# The widget picker's pictures: draws one per filled slot from its default
# design, and names it in the slot's provider xml. Without the property the
# test fails for a filled slot that has none.
./gradlew :app:testDebugUnitTest --tests '*PickerImagesTest' -Ptessera.previews
```

`Shots.states` lists the data states of a category and `FixedData` what each
holds. `src/test/snapshots/light/` has each design in both themes, three fonts,
three colours and the smallest and largest text, and in `*_glow.png` with no,
the designed and the strongest glow. In the app, `flutter test`.
