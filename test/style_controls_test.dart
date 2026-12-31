import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/core/router/app_router.dart';
import 'package:tessera/src/core/theme.dart';
import 'package:tessera/src/features/editor/widgets/controls.dart';
import 'package:tessera/src/features/widgets/models/widget_style.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';

import 'support/fake_app.dart';

const _classic = DraftTarget('clock.minimal');
const _themed = DraftTarget('clock.flip_instrument');

Future<ProviderContainer> _open(
  WidgetTester tester,
  FakeEngine engine,
  String design,
) async {
  tester.view
    ..physicalSize = const Size(420, 3200)
    ..devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final container = await fakeContainer(engine, prefs: {'introSeen': true});
  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: MaterialApp.router(
        theme: tesseraTheme(Brightness.light),
        routerConfig: createRouter(initialLocation: '/design/$design'),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return container;
}

Future<void> _tap(WidgetTester tester, Finder finder) async {
  await tester.ensureVisible(finder);
  await tester.pumpAndSettle();
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

/// The slider of the row labelled [label].
Finder _slider(String label) => find.descendant(
  of: find.byWidgetPredicate((w) => w is LabeledSlider && w.label == label),
  matching: find.byType(Slider),
);

Future<void> _drag(WidgetTester tester, String label, double by) async {
  await tester.ensureVisible(_slider(label));
  await tester.drag(_slider(label), Offset(by, 0));
  await tester.pumpAndSettle();
}

void main() {
  WidgetStyle draft(ProviderContainer container, EditTarget target) =>
      container.read(storeProvider).draft(target.design)!;

  testWidgets('every slider of a Classic design is kept in the draft', (
    tester,
  ) async {
    final container = await _open(tester, FakeEngine(), 'clock.minimal');
    for (final label in ['Size', 'Spacing', 'Corners', 'Padding']) {
      await _drag(tester, label, 500);
    }
    await _drag(tester, 'Opacity', -500);

    final saved = draft(container, _classic);
    expect(saved.scale, WidgetStyle.maxScale);
    expect(saved.tracking, WidgetStyle.maxTracking);
    expect(saved.radius, WidgetStyle.maxRadius);
    expect(saved.padding, WidgetStyle.maxPadding);
    expect(saved.opacity, 0);
  });

  testWidgets('a font takes the nearest weight it has', (tester) async {
    final container = await _open(tester, FakeEngine(), 'clock.minimal');
    await tester.scrollUntilVisible(
      find.text('INSTRUMENT SERIF'),
      100,
      scrollable: find
          .descendant(
            of: find.widgetWithText(Section, 'TYPOGRAPHY'),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    await _tap(tester, find.text('INSTRUMENT SERIF'));
    expect(draft(container, _classic).font, 'serif');
    expect(draft(container, _classic).weight, 400);
    expect(find.text('Instrument Serif comes in one weight'), findsOneWidget);
  });

  testWidgets('a swatch and a mixed colour are kept', (tester) async {
    final container = await _open(tester, FakeEngine(), 'clock.minimal');
    final text = find.byType(SwatchRow).first;
    Finder dot(int i) =>
        find.descendant(of: text, matching: find.byType(ColorDot)).at(i);
    final swatch = tester.widget<ColorDot>(dot(2)).color!;
    await _tap(tester, dot(2));
    expect(draft(container, _classic).text, swatch);

    final custom = find.descendant(
      of: text,
      matching: find.bySemanticsLabel('Custom colour'),
    );
    await _tap(tester, custom);
    await _drag(tester, 'Hue', 400);
    await _drag(tester, 'Chroma', 400);
    await _drag(tester, 'Light', 400);
    await _tap(tester, find.text('Use colour'));
    final mixed = draft(container, _classic).text;
    expect(mixed, const HSVColor.fromAHSV(1, 360, 1, 1).toColor());
    expect(tester.widget<ColorDot>(dot(swatches.length)).color, mixed);
  });

  testWidgets('a gradient has two colours and a transparent surface none', (
    tester,
  ) async {
    final container = await _open(tester, FakeEngine(), 'clock.minimal');
    await _tap(tester, find.text(BgKind.gradient.label));
    expect(find.text('Blends into'), findsOneWidget);
    Finder lastDot(int row) => find
        .descendant(
          of: find.byType(SwatchRow).at(row),
          matching: find.byType(ColorDot),
        )
        .at(1);
    await _tap(tester, lastDot(2));
    await _tap(tester, lastDot(3));
    final background = draft(container, _classic).background;
    expect(background.kind, BgKind.gradient);
    expect(background.color, swatches[1]);
    expect(background.color2, swatches[1]);

    await _tap(tester, find.text(BgKind.transparent.label));
    expect(find.byType(SwatchRow), findsNWidgets(2));
  });

  testWidgets('an Instrument design takes a named accent and a theme', (
    tester,
  ) async {
    final container = await _open(
      tester,
      FakeEngine(),
      'clock.flip_instrument',
    );
    await _tap(tester, find.bySemanticsLabel('Sky'));
    await _tap(tester, find.text('Light'));
    await _tap(tester, find.text('Date'));

    final saved = draft(container, _themed);
    expect(saved.accent, const Color(0xFF3AA0FF));
    expect(saved.toggles['theme'], 'light');
    expect(saved.toggles['date'], isFalse);
  });

  testWidgets('more options than a track holds wrap as pills', (tester) async {
    String? picked;
    await tester.pumpWidget(
      MaterialApp(
        theme: tesseraTheme(Brightness.light),
        home: Scaffold(
          body: OptionPicker(
            options: {for (var i = 0; i < 7; i++) '$i': 'Option $i'},
            selected: '0',
            onSelected: (v) => picked = v,
          ),
        ),
      ),
    );
    expect(find.byType(ChoicePill), findsNWidgets(7));
    await tester.tap(find.text('Option 6'));
    expect(picked, '6');
  });
}
