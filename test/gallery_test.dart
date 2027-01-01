import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/gallery/screens/gallery_screen.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';
import 'package:tessera/src/features/widgets/widgets/native_preview.dart';

import 'support/fake_app.dart';

void main() {
  testWidgets('placed widgets show on the home-screen strip', (tester) async {
    final engine = FakeEngine()
      ..placedWidgets.add(
        const PlacedWidget(
          id: 3,
          category: 'clock',
          size: 'wide',
          bound: true,
          design: 'clock.minimal',
          style: style,
        ),
      );
    final container = await fakeContainer(engine, prefs: {'introSeen': true});
    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(find.text('ON YOUR HOME SCREEN'), findsOneWidget);
    expect(find.bySemanticsLabel('Edit Minimal'), findsOneWidget);
  });

  testWidgets('the scrolling title never runs into the first card', (
    tester,
  ) async {
    tester.view
      ..physicalSize = const Size(411, 420)
      ..devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final engine = FakeEngine()
      ..placedWidgets.add(
        const PlacedWidget(
          id: 3,
          category: 'clock',
          size: 'wide',
          bound: false,
          design: 'clock.minimal',
          style: style,
        ),
      );
    final container = await fakeContainer(engine, prefs: {'introSeen': true});
    await tester.pumpWidget(
      themed(container, const GalleryScreen(configuring: 3)),
    );
    await tester.pumpAndSettle();

    final scroll = tester
        .widget<CustomScrollView>(find.byType(CustomScrollView))
        .controller!;
    for (final offset in [40.0, 80.0, 120.0]) {
      scroll.jumpTo(offset.clamp(0, scroll.position.maxScrollExtent));
      await tester.pump();
      expect(
        tester.getRect(find.text('Choose a design')).bottom,
        lessThanOrEqualTo(tester.getRect(find.byType(Hero).first).top),
      );
    }
  });

  testWidgets('the gallery opens on Instrument and keeps Classic a tap away', (
    tester,
  ) async {
    final container = await fakeContainer(
      FakeEngine(),
      prefs: {'introSeen': true},
    );
    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();
    expect(find.bySemanticsLabel('Amber'), findsOneWidget);
    expect(find.text('Split-flap cards.'), findsOneWidget);
    // Instrument has no notes in this catalog, so there is no tab for them.
    expect(find.widgetWithText(Tab, 'Note'), findsNothing);

    await tester.tap(find.text('Classic'));
    await tester.pumpAndSettle();
    expect(find.bySemanticsLabel('Amber'), findsNothing);
    expect(find.text('Time and date.'), findsOneWidget);
    expect(find.widgetWithText(Tab, 'Note'), findsOneWidget);
  });

  testWidgets('an Instrument design shows dark and light, a Classic one only '
      'its own look', (tester) async {
    final container = await fakeContainer(
      FakeEngine(),
      prefs: {'introSeen': true},
    );
    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();
    Iterable<Object?> themes() => tester
        .widgetList<NativePreview>(find.byType(NativePreview))
        .map((p) => p.style.toggles['theme']);
    expect(themes(), ['dark', 'light']);

    await tester.tap(find.text('Classic'));
    await tester.pumpAndSettle();
    expect(themes(), everyElement(isNull));
  });

  testWidgets(
    'every design is under its category, which has a tab of its own',
    (tester) async {
      tester.view
        ..physicalSize = const Size(411, 2600)
        ..devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final container = await fakeContainer(
        FakeEngine(),
        prefs: {'introSeen': true},
      );
      await tester.pumpWidget(themed(container, const GalleryScreen()));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Classic'));
      await tester.pumpAndSettle();
      // The tab, the heading, and the design named after its category.
      expect(find.text('Clock'), findsNWidgets(2));
      expect(find.text('Note'), findsNWidgets(3));

      await tester.tap(find.widgetWithText(Tab, 'Note'));
      await tester.pumpAndSettle();
      expect(find.text('Clock'), findsOneWidget);
      expect(find.text('Note'), findsNWidgets(2));
      expect(find.text('Time and date.'), findsNothing);
    },
  );

  testWidgets('an accent recolours drafts that wore the last one', (
    tester,
  ) async {
    final engine = FakeEngine();
    final container = await fakeContainer(engine, prefs: {'introSeen': true});
    const design = DraftTarget('clock.flip_instrument');
    final store = container.read(storeProvider);
    container.listen(styleProvider(design), (_, _) {});
    expect(container.read(styleProvider(design)).accent, catalog.accent);

    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();
    await tester.tap(find.bySemanticsLabel('Sky'));
    await tester.pumpAndSettle();
    const sky = Color(0xFF3AA0FF);
    expect(engine.accent, sky);
    expect(container.read(styleProvider(design)).accent, sky);

    const own = Color(0xFF112233);
    await store.saveDraft(design.design, style.copyWith(accent: own));
    await container.read(accentProvider.notifier).choose(catalog.accent);
    expect(container.read(styleProvider(design)).accent, own);
  });

  testWidgets('only cards near the screen have their pictures drawn', (
    tester,
  ) async {
    const many = 20;
    final engine = FakeEngine();
    final container = await fakeContainer(
      engine,
      prefs: {'introSeen': true},
      designs: Catalog(
        fonts: catalog.fonts,
        collections: catalog.collections,
        accents: catalog.accents,
        accent: catalog.accent,
        categories: [
          for (var i = 0; i < many; i++) CategoryInfo('c$i', 'Category $i'),
        ],
        designs: [
          for (var i = 0; i < many; i++)
            DesignInfo(
              id: 'c$i.only',
              category: 'c$i',
              collection: catalog.collections.first.id,
              name: 'Design $i',
              blurb: 'One of many.',
              motion: null,
              sizes: const [SizeInfo('small', 2, 2, 170, 170)],
              defaults: style,
              toggles: const [],
            ),
        ],
      ),
    );
    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();
    expect(engine.rendered.toSet(), contains('c0.only'));
    expect(engine.rendered.toSet().length, lessThan(5));

    await tester.dragUntilVisible(
      find.text('Design ${many - 1}'),
      find.byType(CustomScrollView),
      const Offset(0, -400),
    );
    expect(engine.rendered, contains('c${many - 1}.only'));
    await tester.pumpAndSettle();

    // On the way back nothing has changed, so nothing is drawn again.
    Future<void> toTop() async {
      await tester.dragUntilVisible(
        find.text('Design 0'),
        find.byType(CustomScrollView),
        const Offset(0, 400),
      );
      await tester.pumpAndSettle();
    }

    final drawn = engine.rendered.length;
    await toTop();
    expect(engine.rendered, hasLength(drawn));

    // New data redraws what is on screen and leaves the rest until it is seen.
    container.read(dataRevisionProvider.notifier).state++;
    await tester.pumpAndSettle();
    final again = engine.rendered.skip(drawn).toSet();
    expect(again, contains('c0.only'));
    expect(again.length, lessThan(5));
  });

  test('the minute is silent until it turns', () async {
    final container = ProviderContainer();
    addTearDown(container.dispose);
    container.listen(minuteProvider, (_, _) {});
    await Future<void>.delayed(Duration.zero);
    expect(container.read(minuteProvider).isLoading, isTrue);
  });
}
