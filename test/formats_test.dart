import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/core/router/app_router.dart';
import 'package:tessera/src/core/theme.dart';
import 'package:tessera/src/features/settings/settings_screen.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/models/widget_content.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'support/fake_app.dart';

final _catalog = Catalog(
  fonts: catalog.fonts,
  collections: catalog.collections,
  accents: catalog.accents,
  accent: catalog.accent,
  categories: catalog.categories,
  formats: catalog.formats,
  designs: const [
    DesignInfo(
      id: 'clock.dated',
      category: 'clock',
      collection: 'classic',
      name: 'Dated',
      blurb: '',
      motion: null,
      sizes: [SizeInfo('wide', 4, 2, 350, 170)],
      defaults: style,
      toggles: [],
      formats: {'hours', 'dateFormat'},
    ),
  ],
);

Future<void> _tap(WidgetTester tester, String label) async {
  await tester.ensureVisible(find.text(label));
  await tester.pumpAndSettle();
  await tester.tap(find.text(label));
  await tester.pumpAndSettle();
}

Future<ProviderContainer> _show(
  WidgetTester tester,
  FakeEngine engine,
  Widget Function(ProviderContainer) app,
) async {
  tester.view
    ..physicalSize = const Size(420, 3200)
    ..devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final container = await fakeContainer(
    engine,
    prefs: {'introSeen': true},
    designs: _catalog,
  );
  await tester.pumpWidget(app(container));
  await tester.pumpAndSettle();
  return container;
}

void main() {
  testWidgets('Settings sets a format for the whole app', (tester) async {
    final engine = FakeEngine();
    final container = await _show(
      tester,
      engine,
      (c) => themed(c, const SettingsScreen()),
    );
    expect(
      find.text(
        'Used by every widget, unless you change one in its own settings',
      ),
      findsOneWidget,
    );
    await _tap(tester, 'Dec 31');
    await _tap(tester, '°F and mph');

    expect(engine.formats, [('dateFormat', 'month'), ('units', 'f')]);
    expect(container.read(formatsProvider)['dateFormat'], 'month');
  });

  testWidgets('a widget offers its design\'s formats, the app\'s first and '
      'named', (tester) async {
    final engine = FakeEngine()
      ..placedWidgets.add(
        const PlacedWidget(
          id: 1,
          category: 'clock',
          size: 'wide',
          bound: true,
          design: 'clock.dated',
          style: style,
        ),
      );
    final container = await _show(
      tester,
      engine,
      (c) => UncontrolledProviderScope(
        container: c,
        child: MaterialApp.router(
          theme: tesseraTheme(Brightness.light),
          routerConfig: createRouter(initialLocation: '/widget/1'),
        ),
      ),
    );
    expect(find.text('Hour format'), findsOneWidget);
    expect(find.text('Units'), findsNothing);
    expect(find.text('Same as app (System)'), findsOneWidget);
    expect(find.text('Same as app (31 Dec)'), findsOneWidget);

    await container.read(formatsProvider.notifier).choose('hours', '24');
    await tester.pumpAndSettle();
    expect(find.text('Same as app (24-hour)'), findsOneWidget);

    await _tap(tester, '12-hour');
    await tester.pump(const Duration(milliseconds: 400));
    expect(engine.binds.last.$3.toggles['hours'], '12');
    await _tap(tester, 'Same as app (24-hour)');
    await tester.pump(const Duration(milliseconds: 400));
    expect(engine.binds.last.$3.toggles['hours'], 'app');
  });

  testWidgets('Settings sets the app\'s place by the phone and renames it', (
    tester,
  ) async {
    final engine = FakeEngine();
    final container = await _show(
      tester,
      engine,
      (c) => themed(c, const SettingsScreen()),
    );
    await _tap(tester, 'Use my location');
    expect(engine.appPlace!.name, 'My location');

    await tester.enterText(
      find.widgetWithText(TextField, 'Name on widgets'),
      '  Home ',
    );
    // Left at once: the name is still stored.
    await tester.pumpWidget(const SizedBox());
    await tester.pump(const Duration(milliseconds: 700));
    expect(engine.appPlace!.name, 'Home');
    await tester.pumpWidget(themed(container, const SettingsScreen()));
    await tester.pumpAndSettle();
    await _tap(tester, 'Use my location');
    expect(engine.locateNames.last, 'Home', reason: 'a new read keeps it');
  });

  test('a place saved before the phone could give one reads as picked', () {
    final city = City.fromJson(const {
      'name': 'Porto',
      'region': '',
      'latitude': 41.1,
      'longitude': -8.6,
      'zone': null,
    });
    expect(city.fromPhone, isFalse);
  });

  test('the app\'s place is read again with the live data', () async {
    const porto = City(
      name: 'Porto',
      region: '',
      latitude: 41.15,
      longitude: -8.61,
      zone: 'Europe/Lisbon',
    );
    final engine = FakeEngine();
    final container = await fakeContainer(engine);
    addTearDown(container.dispose);
    expect(container.read(appPlaceProvider), isNull);
    await Future<void>.delayed(Duration.zero);
    engine.appPlace = porto;
    container.read(dataRevisionProvider.notifier).state++;
    await Future<void>.delayed(Duration.zero);
    expect(container.read(appPlaceProvider), porto);
  });
}
