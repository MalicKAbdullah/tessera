import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:tessera/src/core/theme.dart';
import 'package:tessera/src/features/editor/screens/editor_screen.dart';
import 'package:tessera/src/features/editor/widgets/content_controls.dart';
import 'package:tessera/src/features/editor/widgets/controls.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/models/widget_content.dart';
import 'package:tessera/src/features/widgets/models/widget_style.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';
import 'package:tessera/src/features/widgets/widgets/native_preview.dart';
import 'package:tessera/src/features/widgets/services/engine.dart';

import 'support/fake_app.dart';

const _target = DraftTarget('clock.minimal');

Future<ProviderContainer> _pumpEditor(
  WidgetTester tester,
  FakeEngine engine, {
  String design = 'clock.minimal',
  Size screen = const Size(420, 3200),
}) async {
  tester.view
    ..physicalSize = screen
    ..devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final container = await fakeContainer(engine);
  final router = GoRouter(
    initialLocation: '/design/$design',
    routes: [
      GoRoute(
        path: '/',
        builder: (_, _) => const Scaffold(body: Text('gallery')),
        routes: [
          GoRoute(
            path: 'design/:design',
            builder: (_, state) =>
                DraftEditorScreen(design: state.pathParameters['design']!),
          ),
        ],
      ),
    ],
  );
  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: MaterialApp.router(
        theme: tesseraTheme(Brightness.light),
        routerConfig: router,
      ),
    ),
  );
  await tester.pumpAndSettle();
  return container;
}

void main() {
  testWidgets('nothing covers a focused field while the keyboard is up', (
    tester,
  ) async {
    const screen = Size(411, 914);
    const keyboard = 340.0;
    await _pumpEditor(
      tester,
      FakeEngine(),
      design: 'note.classic',
      screen: screen,
    );
    // The status bar.
    tester.view.padding = const FakeViewPadding(top: 52);
    await tester.pumpAndSettle();
    final field = find.byType(TextField).first;
    await tester.ensureVisible(field);
    await tester.pumpAndSettle();
    await tester.tap(field);
    tester.view.viewInsets = const FakeViewPadding(bottom: keyboard);
    await tester.pumpAndSettle();

    final box = tester.getRect(field);
    expect(box.bottom, lessThanOrEqualTo(screen.height - keyboard));
    for (final point in [box.topCenter, box.center, box.bottomCenter]) {
      final hit = tester.hitTestOnBinding(
        point.translate(0, point == box.bottomCenter ? -1 : 1),
      );
      expect(
        hit.path.map((e) => e.target),
        contains(tester.renderObject(field)),
        reason: 'something is drawn over the field at $point',
      );
    }
  });

  testWidgets('a surface choice updates the preview style and the draft', (
    tester,
  ) async {
    final container = await _pumpEditor(tester, FakeEngine());
    await tester.tap(find.text('Gradient'));
    await tester.pumpAndSettle();

    expect(
      container.read(styleProvider(_target)).background.kind,
      BgKind.gradient,
    );
    expect(
      container.read(storeProvider).draft(_target.design)!.background.kind,
      BgKind.gradient,
    );
    expect(find.text('Blends into'), findsOneWidget);
  });

  testWidgets('a photo surface opens the picker and keeps the pick', (
    tester,
  ) async {
    final engine = FakeEngine();
    final container = await _pumpEditor(tester, engine);

    await tester.tap(find.text('Photo'));
    await tester.pumpAndSettle();
    expect(
      container.read(styleProvider(_target)).background.kind,
      BgKind.solid,
      reason: 'a cancelled pick keeps the surface',
    );

    engine.pickedBackground = '3f1c0a9e5b7d2c4e6f8a0b1c2d3e4f50';
    await tester.tap(find.text('Photo'));
    await tester.pumpAndSettle();
    final bg = container.read(styleProvider(_target)).background;
    expect(bg.kind, BgKind.photo);
    expect(bg.photo, '3f1c0a9e5b7d2c4e6f8a0b1c2d3e4f50');
    expect(
      container.read(storeProvider).draft(_target.design)!.background.photo,
      '3f1c0a9e5b7d2c4e6f8a0b1c2d3e4f50',
    );
    expect(find.text('Choose another photo'), findsOneWidget);
  });

  testWidgets('a design toggle flips from its default', (tester) async {
    final container = await _pumpEditor(tester, FakeEngine());
    await tester.tap(find.text('Seconds'));
    await tester.pumpAndSettle();
    expect(container.read(styleProvider(_target)).toggles['seconds'], true);
  });

  testWidgets('switching size re-targets the pin action', (tester) async {
    await _pumpEditor(tester, FakeEngine());
    expect(find.text('Add 4×2 to home screen'), findsOneWidget);
    await tester.tap(find.text('2×2'));
    await tester.pumpAndSettle();
    expect(find.text('Add 2×2 to home screen'), findsOneWidget);
  });

  testWidgets('reset restores the design defaults', (tester) async {
    final container = await _pumpEditor(tester, FakeEngine());
    await tester.tap(find.text('Gradient'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Reset to design defaults'));
    await tester.pumpAndSettle();
    expect(container.read(styleProvider(_target)), style);
  });

  testWidgets('a declined pin says so and offers another try', (tester) async {
    await _pumpEditor(tester, FakeEngine()..pinAccepted = false);
    await tester.tap(find.text('Add 4×2 to home screen'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Your launcher declined'), findsOneWidget);
    expect(find.text('Try again'), findsOneWidget);
  });

  testWidgets('a pin counts as placed only when the widget arrives', (
    tester,
  ) async {
    final engine = FakeEngine();
    final container = await _pumpEditor(tester, engine);
    await tester.tap(find.text('Add 4×2 to home screen'));
    await tester.pumpAndSettle();
    expect(find.text('Confirm in the launcher prompt'), findsOneWidget);

    engine.placedWidgets.add(
      const PlacedWidget(
        id: 12,
        category: 'clock',
        size: 'wide',
        bound: true,
        design: 'clock.minimal',
        style: style,
      ),
    );
    container.read(dataRevisionProvider.notifier).state++;
    await tester.pump();
    await tester.pump();
    expect(find.text('On your home screen'), findsOneWidget);
    expect(engine.homeShown, 1);

    await tester.pumpAndSettle(const Duration(seconds: 1));
    await tester.pump(const Duration(seconds: 2));
    await tester.pumpAndSettle();
    expect(find.text('gallery'), findsOneWidget);
  });

  testWidgets(
    'an Instrument design offers its accent, theme and extras but no surface',
    (tester) async {
      tester.view
        ..physicalSize = const Size(411, 2600)
        ..devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final container = await fakeContainer(FakeEngine());
      await tester.pumpWidget(
        themed(
          container,
          const DraftEditorScreen(design: 'clock.flip_instrument'),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('ACCENT'), findsOneWidget);
      expect(find.text('Theme'), findsOneWidget);
      expect(find.text('Date'), findsOneWidget);
      expect(find.text('Size'), findsOneWidget);
      expect(find.text('Spacing'), findsOneWidget);
      expect(find.text('Opacity'), findsOneWidget);
      expect(find.text('Weight'), findsOneWidget);
      expect(find.text('Corners'), findsOneWidget);
      expect(find.text('SURFACE'), findsNothing);
      expect(find.text('Padding'), findsNothing);

      WidgetStyle shown() =>
          tester.widget<NativePreview>(find.byType(NativePreview)).style;
      await tester.tap(find.text('Dark'));
      await tester.tap(find.text('Date'));
      await tester.pumpAndSettle();
      expect(shown().toggles, {'theme': 'dark', 'date': false});
    },
  );

  testWidgets('an option asks for its access when switched on, once', (
    tester,
  ) async {
    tester.view
      ..physicalSize = const Size(411, 2600)
      ..devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final engine = FakeEngine();
    final container = await fakeContainer(engine);
    await tester.pumpWidget(
      themed(
        container,
        const DraftEditorScreen(design: 'clock.flip_instrument'),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text(access.off), findsNothing);

    await tester.tap(find.text('Live'));
    await tester.pumpAndSettle();
    expect(find.text(access.pitch), findsOneWidget);
    await tester.tap(find.text('Not now'));
    await tester.pumpAndSettle();
    // Declining the explanation leaves the option on and the offer standing.
    expect(find.text(access.off), findsOneWidget);
    await tester.tap(find.text('Allow'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Continue'));
    await tester.pumpAndSettle();
    expect(engine.accessState, AccessState.granted);
    expect(find.text(access.off), findsNothing);
  });

  testWidgets('the weight slider rests only on weights the font has', (
    tester,
  ) async {
    final chosen = <int>[];
    final container = await fakeContainer(FakeEngine());
    Future<void> show(String font) => tester.pumpWidget(
      themed(
        container,
        Scaffold(
          body: WeightSlider(
            font: catalog.font(font),
            weight: 400,
            onChanged: chosen.add,
          ),
        ),
      ),
    );
    await show('sans');
    await tester.drag(find.byType(Slider), const Offset(600, 0));
    await tester.drag(find.byType(Slider), const Offset(-600, 0));
    expect(chosen, isNotEmpty);
    expect(chosen.toSet().difference({100, 400, 700}), isEmpty);

    await show('serif');
    expect(find.byType(Slider), findsNothing);
    expect(find.text('Instrument Serif comes in one weight'), findsOneWidget);
  });

  test('the editor asks for what a design shows and nothing else', () {
    const target = DraftTarget('countdown.board_instrument');
    expect(
      contentControls(const [ContentField.date, ContentField.events], target),
      [isA<CountdownControls>(), isA<EventsControls>()],
    );
    expect(
      contentControls(const [ContentField.date], target).single,
      isA<CountdownControls>(),
    );
    expect(contentControls(const [], target), isEmpty);
  });

  testWidgets('no keyboard comes back over the button once a date is picked', (
    tester,
  ) async {
    const target = DraftTarget('countdown.counter_instrument');
    await tester.pumpWidget(
      ProviderScope(
        overrides: [engineProvider.overrideWithValue(FakeEngine())],
        child: MaterialApp(
          home: Scaffold(
            body: Consumer(
              builder: (context, ref, _) =>
                  ref.watch(contentProvider(target)).hasValue
                  ? const CountdownControls(target: target)
                  : const SizedBox.shrink(),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextFormField), 'Lisbon');
    expect(tester.testTextInput.isVisible, isTrue);
    await tester.tap(find.text('Date'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(tester.testTextInput.isVisible, isFalse);
  });
}
