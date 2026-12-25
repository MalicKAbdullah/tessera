import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/gallery/screens/gallery_screen.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';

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

  testWidgets('the gallery opens on One Light and keeps Classic a tap away', (
    tester,
  ) async {
    final container = await fakeContainer(
      FakeEngine(),
      prefs: {'introSeen': true},
    );
    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();
    expect(find.bySemanticsLabel('Amber'), findsOneWidget);
    expect(find.text('The time lit from behind.'), findsOneWidget);
    // One Light has no notes in this catalog, so there is no tab for them.
    expect(find.widgetWithText(Tab, 'Note'), findsNothing);

    await tester.tap(find.text('Classic'));
    await tester.pumpAndSettle();
    expect(find.bySemanticsLabel('Amber'), findsNothing);
    expect(find.text('Time and date.'), findsOneWidget);
    expect(find.widgetWithText(Tab, 'Note'), findsOneWidget);
  });

  testWidgets('a light colour recolours drafts that wore the last one', (
    tester,
  ) async {
    final engine = FakeEngine();
    final container = await fakeContainer(engine, prefs: {'introSeen': true});
    const design = DraftTarget('clock.light');
    final store = container.read(storeProvider);
    container.listen(styleProvider(design), (_, _) {});
    expect(container.read(styleProvider(design)).accent, catalog.light);

    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();
    await tester.tap(find.bySemanticsLabel('Sky'));
    await tester.pumpAndSettle();
    const sky = Color(0xFF3AA0FF);
    expect(engine.light, sky);
    expect(container.read(styleProvider(design)).accent, sky);

    const own = Color(0xFF112233);
    await store.saveDraft(design.design, style.copyWith(accent: own));
    await container.read(lightProvider.notifier).choose(catalog.light);
    expect(container.read(styleProvider(design)).accent, own);
  });

  testWidgets('the collection glow changes drafts that wore the last one, '
      'when the finger lifts', (tester) async {
    final engine = FakeEngine();
    final container = await fakeContainer(engine, prefs: {'introSeen': true});
    const design = DraftTarget('clock.light');
    container.listen(styleProvider(design), (_, _) {});
    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();

    final slider = find.byType(Slider);
    final drag = await tester.startGesture(tester.getCenter(slider));
    await drag.moveBy(const Offset(-600, 0));
    await tester.pump();
    expect(engine.glow, isNull);
    await drag.up();
    await tester.pumpAndSettle();
    expect(engine.glow, 0);
    expect(find.text('None'), findsOneWidget);
    expect(container.read(styleProvider(design)).glow, 0);

    container
        .read(styleProvider(design).notifier)
        .update((s) => s.copyWith(glow: 0.5));
    await container.read(glowProvider.notifier).choose(2);
    expect(container.read(styleProvider(design)).glow, 0.5);
  });
}
