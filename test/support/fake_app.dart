import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:core_star/core_star.dart';
import 'package:core_theme/core_theme.dart';
import 'package:core_update/core_update.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:tessera/src/core/theme.dart';
import 'package:tessera/src/features/settings/settings_providers.dart';
import 'package:tessera/src/features/widgets/data/tessera_store.dart';
import 'package:tessera/src/features/widgets/data/vault.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/models/photo_album.dart';
import 'package:tessera/src/features/widgets/models/tap_choice.dart';
import 'package:tessera/src/features/widgets/models/widget_content.dart';
import 'package:tessera/src/features/widgets/models/widget_style.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';
import 'package:tessera/src/features/widgets/services/engine.dart';
import 'package:tessera/src/features/widgets/services/weather_service.dart';

/// A widget the user has not filled in.
const empty = WidgetContent(
  album: PhotoAlbum(photos: [], caption: '', max: 12),
);

/// A 1×1 transparent PNG.
final pixel = base64Decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==',
);

const style = WidgetStyle(
  font: 'sans',
  weight: 400,
  scale: 1,
  tracking: 0,
  text: Color(0xFFFFFFFF),
  accent: Color(0xFFD4FF3A),
  background: Background(
    kind: BgKind.solid,
    color: Color(0xFF0C0C0D),
    color2: Color(0xFF1F2023),
  ),
  opacity: 1,
  radius: 24,
  padding: 16,
);

const access = AccessInfo(
  id: 'notifications',
  title: 'Notifications',
  on: null,
  off: 'Allow notifications.',
  blocked: 'Notifications are off.',
  pitch: 'Show when live speed is running',
  points: ['It is silent.'],
);

const catalog = Catalog(
  fonts: [
    FontInfo('sans', 'Inter Tight', [100, 400, 700]),
    FontInfo('mono', 'JetBrains Mono', [400, 700]),
    FontInfo('serif', 'Instrument Serif', [400]),
  ],
  collections: [
    CollectionInfo('instrument', 'Instrument'),
    CollectionInfo('classic', 'Classic'),
  ],
  accents: [
    AccentInfo('Amber', Color(0xFFFFA62B)),
    AccentInfo('Sky', Color(0xFF3AA0FF)),
  ],
  accent: Color(0xFFFFA62B),
  formats: [
    ChoiceToggle('hours', 'Hour format', {
      'system': 'System',
      '12': '12-hour',
      '24': '24-hour',
    }, 'system'),
    ChoiceToggle('dateFormat', 'Date format', {
      'design': '31 Dec',
      'month': 'Dec 31',
      'yyyy/MM/dd': '2026/12/31',
    }, 'design'),
    ChoiceToggle('week', 'Week starts on', {
      'region': 'Phone\'s region',
      'monday': 'Monday',
      'sunday': 'Sunday',
      'saturday': 'Saturday',
    }, 'region'),
    ChoiceToggle('units', 'Units', {
      'c': '°C and km/h',
      'f': '°F and mph',
    }, 'c'),
  ],
  categories: [CategoryInfo('clock', 'Clock'), CategoryInfo('note', 'Note')],
  designs: [
    DesignInfo(
      id: 'clock.flip_instrument',
      category: 'clock',
      collection: 'instrument',
      name: 'Flip clock',
      blurb: 'Split-flap cards.',
      motion: null,
      sizes: [SizeInfo('wide', 4, 2, 350, 170)],
      defaults: style,
      toggles: [
        ChoiceToggle('theme', 'Theme', {
          'system': 'System',
          'dark': 'Dark',
          'light': 'Light',
        }, 'system'),
        SwitchToggle('date', 'Date', true),
        SwitchToggle('live', 'Live', false, note: 'Costs.', access: access),
      ],
    ),
    DesignInfo(
      id: 'clock.minimal',
      category: 'clock',
      collection: 'classic',
      name: 'Minimal',
      blurb: 'Time and date.',
      motion: null,
      sizes: [
        SizeInfo('wide', 4, 2, 350, 170),
        SizeInfo('small', 2, 2, 170, 170),
      ],
      defaults: style,
      toggles: [SwitchToggle('seconds', 'Seconds', false)],
    ),
    DesignInfo(
      id: 'note.classic',
      category: 'note',
      collection: 'classic',
      name: 'Note',
      blurb: 'A line worth keeping.',
      motion: null,
      sizes: [
        SizeInfo('wide', 4, 2, 350, 170),
        SizeInfo('small', 2, 2, 170, 170),
      ],
      defaults: style,
      toggles: [],
      asks: [ContentField.note],
    ),
  ],
);

class FakeEngine extends Engine {
  bool pinAccepted = true;
  final List<PlacedWidget> placedWidgets = [];

  /// Preview PNG per size id; sizes without one render [pixel].
  final Map<String, Uint8List> previews = {};

  /// The design of every preview asked for, in order.
  final List<String> rendered = [];

  /// Specimen PNG per font key; fonts without one render [pixel].
  final Map<String, Uint8List> specimens = {};

  @override
  Future<Uint8List> render(
    String design,
    WidgetStyle style,
    SizeInfo size, {
    WidgetContent? content,
    int? widgetId,
  }) {
    rendered.add(design);
    return Future.value(previews[size.id] ?? pixel);
  }

  /// Content per placed widget id; null is the next widget's.
  final Map<int?, WidgetContent> contents = {};

  @override
  Future<WidgetContent> content(String design, {int? widgetId}) =>
      Future.value(contents[widgetId] ?? empty);

  @override
  Future<void> setContent(
    String design,
    WidgetContent content, {
    int? widgetId,
  }) async => contents[widgetId] = content;

  /// Content handed over from an earlier version.
  final List<Map<String, dynamic>> settled = [];

  @override
  Future<void> settleContent(Map<String, dynamic> content) async =>
      settled.add(content);

  /// What the launcher's configure step placed.
  WidgetContent? configured;

  @override
  Future<void> finishConfigure(
    String design,
    WidgetStyle style,
    WidgetContent? content,
    TapChoice? tap,
  ) async {
    configured = content;
    configuredTap = tap;
  }

  TapChoice? configuredTap;

  /// Every tap set on a placed widget, in order.
  final List<(int, TapChoice?)> taps = [];

  @override
  Future<bool> setTap(int id, TapChoice? tap) async {
    taps.add((id, tap));
    return true;
  }

  List<InstalledApp> installed = const [];

  @override
  Future<List<InstalledApp>> apps() async => installed;

  @override
  Future<Uint8List?> appIcon(String component) async => pixel;

  /// What the next photo pick imports, and how many each pick asked for.
  List<AlbumPhoto> photos = const [];
  final List<int> photosAsked = [];

  @override
  Future<List<AlbumPhoto>> pickPhotos(int max) async {
    photosAsked.add(max);
    return photos;
  }

  @override
  Future<Uint8List> photoBytes(String id) async => pixel;

  /// The city of every forecast asked for.
  final List<City> forecasts = [];

  @override
  Future<void> refreshWeather(City city) async => forecasts.add(city);

  /// What the document picker returns; null is a cancelled pick.
  Uint8List? pickedText;

  @override
  Future<Uint8List?> pickText() async => pickedText;

  @override
  Future<Uint8List> specimen(
    String font,
    int weight,
    String text,
    double size,
    Color color,
  ) => Future.value(specimens[font] ?? pixel);

  @override
  Future<List<PlacedWidget>> placed() => Future.value(List.of(placedWidgets));

  /// Every bind the editor pushed, in order.
  final List<(int, String, WidgetStyle)> binds = [];

  /// While set, a placed widget is redrawn only once it completes.
  Completer<void>? drawing;

  @override
  Future<bool> bind(int id, String design, WidgetStyle style) async {
    if (!placedWidgets.any((p) => p.id == id)) return false;
    binds.add((id, design, style));
    await drawing?.future;
    return true;
  }

  /// What the user has allowed, and what they answer when asked.
  AccessState accessState = AccessState.ask;
  AccessState answer = AccessState.granted;

  @override
  Future<AccessState> access(String id) => Future.value(accessState);

  @override
  Future<AccessState> requestAccess(String id) =>
      Future.value(accessState = answer);

  /// Every app-wide format set, in order.
  final List<(String, String)> formats = [];

  @override
  Future<void> setFormat(String key, String value) async =>
      formats.add((key, value));

  City? appPlace;

  @override
  Future<City?> place() async => appPlace;

  @override
  Future<void> setPlace(City city) async => appPlace = city;

  /// How the next ask for the phone's place ends, and where it is.
  LocateStatus located = LocateStatus.found;

  /// The names asked for, in order.
  final List<String> locateNames = [];

  @override
  Future<Located> locate(String name) async {
    locateNames.add(name);
    return (
      status: located,
      city: located == LocateStatus.found
          ? City(
              name: name,
              region: '',
              latitude: 31.55,
              longitude: 74.34,
              zone: 'Asia/Karachi',
              fromPhone: true,
            )
          : null,
    );
  }

  /// The settings pages the app was sent to.
  final List<String> opened = [];

  @override
  Future<void> openAppSettings() async => opened.add('app');

  @override
  Future<void> openLocationSettings() async => opened.add('location');

  Color? accent;

  @override
  Future<void> setAccent(Color color) async => accent = color;

  /// What the photo picker returns; null is a cancelled pick.
  String? pickedBackground;

  @override
  Future<String?> pickBackground() => Future.value(pickedBackground);

  @override
  Future<bool> canPin() => Future.value(true);

  @override
  Future<bool> pin(
    String design,
    WidgetStyle style,
    SizeInfo size,
    WidgetContent? content,
    TapChoice? tap,
  ) {
    pinnedTap = tap;
    return Future.value(pinAccepted);
  }

  TapChoice? pinnedTap;

  /// How often the app sent the user to the home screen.
  int homeShown = 0;

  @override
  Future<void> showHome() async => homeShown++;
}

/// Documents kept in memory, as JSON round-trips like the encrypted vault.
class MemoryDocuments implements Documents {
  final Map<String, String> docs = {};

  @override
  Future<Object?> read(String name) async =>
      docs[name] == null ? null : jsonDecode(docs[name]!);

  @override
  Future<void> write(String name, Object? value) async =>
      docs[name] = jsonEncode(value);
}

/// Answers every check with [next], without touching the network.
class FakeUpdateService implements IUpdateService {
  UpdateCheck next = const UpToDate();
  final opened = <UpdateInfo>[];

  @override
  Future<UpdateCheck> check() => Future.value(next);

  @override
  Future<bool> openDownload(UpdateInfo info) {
    opened.add(info);
    return Future.value(true);
  }
}

class _MemoryStarStore implements StarStore {
  String? value;

  @override
  Future<String?> read() async => value;

  @override
  Future<void> write(String value) async => this.value = value;
}

/// The star request of an app installed at [installedAt], just now unless
/// given. Pages it opens are added to [opened].
StarPrompt fakeStar({DateTime? installedAt, List<Uri>? opened}) => StarPrompt(
  const StarProject(
    appName: 'Tessera',
    owner: 'MalicKAbdullah',
    repo: 'tessera',
  ),
  store: _MemoryStarStore(),
  installTime: () async => installedAt ?? DateTime.now(),
  launch: (link) async {
    opened?.add(link);
    return true;
  },
);

Future<ProviderContainer> fakeContainer(
  FakeEngine engine, {
  Map<String, Object> prefs = const {},
  IUpdateService? updates,
  StarPrompt? star,
  Catalog designs = catalog,
  WeatherService? weather,
}) async {
  SharedPreferences.setMockInitialValues(prefs);
  final sp = await SharedPreferences.getInstance();
  final store = await TesseraStore.open(sp, MemoryDocuments());
  final appearance = await AppearanceController.load();
  return ProviderContainer(
    overrides: [
      sharedPreferencesProvider.overrideWithValue(sp),
      storeProvider.overrideWithValue(store),
      engineProvider.overrideWithValue(engine),
      catalogProvider.overrideWithValue(designs),
      minuteProvider.overrideWith((ref) => Stream.value(DateTime(2026))),
      appearanceProvider.overrideWithValue(appearance),
      updateServiceProvider.overrideWithValue(updates ?? FakeUpdateService()),
      appVersionProvider.overrideWith((ref) => '0.2.1'),
      starPromptProvider.overrideWithValue(star ?? fakeStar()),
      if (weather != null) weatherServiceProvider.overrideWithValue(weather),
    ],
  );
}

Widget themed(ProviderContainer container, Widget child, {ThemeData? theme}) =>
    UncontrolledProviderScope(
      container: container,
      child: MaterialApp(
        theme: theme ?? tesseraTheme(Brightness.light),
        home: child,
      ),
    );
