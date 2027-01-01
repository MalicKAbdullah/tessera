import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/core/router/app_router.dart';
import 'package:tessera/src/core/theme.dart';
import 'package:tessera/src/features/editor/widgets/controls.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/models/tap_choice.dart';
import 'package:tessera/src/features/widgets/models/widget_content.dart';
import 'package:tessera/src/features/widgets/services/engine.dart';

import 'support/fake_app.dart';

const _sizes = [SizeInfo('small', 2, 2, 170, 170)];

DesignInfo _design(
  String id, {
  List<ContentField> asks = const [],
  bool takesEveryTap = false,
  String collection = 'classic',
  List<ToggleInfo> toggles = const [],
  Set<StyleControl> settled = const {},
}) => DesignInfo(
  id: id,
  category: id.split('.').first,
  collection: collection,
  name: id,
  blurb: '',
  motion: null,
  sizes: _sizes,
  defaults: style,
  toggles: toggles,
  asks: asks,
  takesEveryTap: takesEveryTap,
  settled: settled,
);

final _catalog = Catalog(
  fonts: catalog.fonts,
  collections: catalog.collections,
  accents: catalog.accents,
  accent: catalog.accent,
  categories: const [
    CategoryInfo(
      'battery',
      'Battery',
      pages: [PhonePageInfo('battery', 'Battery settings')],
    ),
    CategoryInfo('note', 'Note'),
  ],
  designs: [
    _design('battery.cell'),
    _design('battery.torch', takesEveryTap: true),
    _design('note.daily', asks: [ContentField.quotes]),
    _design('battery.sky', settled: {StyleControl.surface}),
    _design(
      'battery.plain_instrument',
      collection: DesignInfo.instrumentCollection,
      toggles: const [
        ChoiceToggle(ToggleInfo.theme, 'Theme', {'system': 'System'}, 'system'),
      ],
      settled: StyleControl.values.toSet().difference({StyleControl.corners}),
    ),
  ],
);

const _maps = InstalledApp('maps/maps.Main', 'Maps');

PlacedWidget _placed(int id, String design, {TapChoice? tap}) => PlacedWidget(
  id: id,
  category: design.split('.').first,
  size: 'small',
  bound: true,
  design: design,
  style: style,
  tap: tap,
);

Future<ProviderContainer> _open(
  WidgetTester tester,
  FakeEngine engine,
  String location,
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
  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: MaterialApp.router(
        theme: tesseraTheme(Brightness.light),
        routerConfig: createRouter(initialLocation: location),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return container;
}

bool _selected(WidgetTester tester, String label) =>
    tester.widget<ChoicePill>(find.widgetWithText(ChoicePill, label)).selected;

void main() {
  testWidgets('an app picked by search is set on the placed widget', (
    tester,
  ) async {
    final engine = FakeEngine()
      ..placedWidgets.add(_placed(1, 'battery.cell'))
      ..installed = const [InstalledApp('clock/clock.Main', 'Clock'), _maps];
    await _open(tester, engine, '/widget/1');
    expect(_selected(tester, 'Open Tessera'), isTrue);

    await tester.tap(find.text('Choose an app'));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.widgetWithText(TextField, 'Search apps'),
      'map',
    );
    await tester.pumpAndSettle();
    expect(find.text('Clock'), findsNothing);
    await tester.tap(find.text('Maps'));
    await tester.pumpAndSettle();

    expect(engine.taps.single, (1, const AppTap('maps/maps.Main')));
    expect(_selected(tester, 'Maps'), isTrue);
  });

  testWidgets('a page or app that is gone shows as Open Tessera', (
    tester,
  ) async {
    final engine = FakeEngine()
      ..placedWidgets.add(
        _placed(1, 'battery.cell', tap: const AppTap('gone/gone.Main')),
      );
    await _open(tester, engine, '/widget/1');
    expect(_selected(tester, 'Open Tessera'), isTrue);
    expect(_selected(tester, 'Choose an app'), isFalse);
  });

  testWidgets('an app removed while Tessera was away is no longer the choice', (
    tester,
  ) async {
    final engine = FakeEngine()
      ..placedWidgets.add(
        _placed(1, 'battery.cell', tap: const AppTap('maps/maps.Main')),
      )
      ..installed = const [_maps];
    await _open(tester, engine, '/widget/1');
    expect(_selected(tester, 'Maps'), isTrue);

    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    engine.installed = const [];
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();

    expect(find.text('Maps'), findsNothing);
    expect(_selected(tester, 'Open Tessera'), isTrue);
  });

  testWidgets('a drafted page travels with the pin', (tester) async {
    final engine = FakeEngine();
    await _open(tester, engine, '/design/battery.cell');
    await tester.tap(find.text('Battery settings'));
    await tester.pumpAndSettle();
    await tester.tap(find.textContaining('to home screen'));
    await tester.pump();
    expect(engine.pinnedTap, const PageTap('battery'));
  });

  testWidgets('placing keeps the choice the widget already had', (
    tester,
  ) async {
    final engine = FakeEngine()
      ..placedWidgets.add(
        _placed(1, 'battery.torch', tap: const PageTap('battery')),
      );
    await _open(tester, engine, '/configure/1/battery.cell');
    expect(_selected(tester, 'Battery settings'), isTrue);
    await tester.tap(find.text('Place widget'));
    expect(engine.configuredTap, const PageTap('battery'));
  });

  testWidgets('a design that settles nothing offers every control', (
    tester,
  ) async {
    await _open(tester, FakeEngine(), '/design/battery.cell');
    for (final label in ['Weight', 'Gradient', 'ACCENT', 'Opacity']) {
      expect(find.text(label), findsOneWidget, reason: label);
    }
  });

  testWidgets('a design that paints its own surface offers the rest', (
    tester,
  ) async {
    await _open(tester, FakeEngine(), '/design/battery.sky');
    expect(find.text('Gradient'), findsNothing);
    expect(find.text('Opacity'), findsOneWidget);
  });

  testWidgets('a theme without an accent is still offered', (tester) async {
    await _open(tester, FakeEngine(), '/design/battery.plain_instrument');
    for (final label in ['Weight', 'Size', 'Spacing', 'ACCENT', 'Opacity']) {
      expect(find.text(label), findsNothing, reason: label);
    }
    expect(find.text('TYPOGRAPHY'), findsNothing);
    expect(find.text('Theme'), findsOneWidget);
    expect(find.text('Corners'), findsOneWidget);
  });

  testWidgets('a design that takes every tap offers no choice', (tester) async {
    await _open(tester, FakeEngine(), '/design/battery.torch');
    expect(find.text('WHEN TAPPED'), findsNothing);
  });

  testWidgets('own quotes are typed or read from a file', (tester) async {
    final engine = FakeEngine()..placedWidgets.add(_placed(1, 'note.daily'));
    await _open(tester, engine, '/widget/1');
    await tester.tap(find.text('My own'));
    await tester.pumpAndSettle();
    final field = find.widgetWithText(TextField, 'Your quotes');
    await tester.enterText(field, 'Be here | Me');
    await tester.pump(const Duration(milliseconds: 400));
    expect(engine.contents[1]!.ownQuotes, isTrue);
    expect(engine.contents[1]!.quotes, const [OwnQuote('Be here', 'Me')]);

    engine.pickedText = Uint8List.fromList([0xC3, 0x28]);
    await tester.tap(find.text('Choose a text file'));
    await tester.pumpAndSettle();
    expect(find.text('That file is not UTF-8 text'), findsOneWidget);
    expect(engine.contents[1]!.quotes, const [OwnQuote('Be here', 'Me')]);

    engine.pickedText = Uint8List.fromList(utf8.encode('One\nTwo | You\n'));
    await tester.tap(find.text('Choose a text file'));
    await tester.pumpAndSettle();
    await tester.pump(const Duration(milliseconds: 400));
    expect(engine.contents[1]!.quotes, const [
      OwnQuote('One'),
      OwnQuote('Two', 'You'),
    ]);
    expect(find.text('One\nTwo | You'), findsOneWidget);
  });

  testWidgets('empty own quotes hold back a new widget, nothing else does', (
    tester,
  ) async {
    final engine = FakeEngine()..placedWidgets.add(_placed(1, 'note.daily'));
    await _open(tester, engine, '/configure/1/note.daily');
    expect(find.text('Place widget'), findsOneWidget);
    await tester.tap(find.text('My own'));
    await tester.pumpAndSettle();
    expect(find.text('Add a quote first'), findsOneWidget);
  });
}
