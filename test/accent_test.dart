import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';

import 'support/fake_app.dart';

DesignInfo _themed(String id) => DesignInfo(
  id: id,
  category: 'clock',
  collection: DesignInfo.instrumentCollection,
  name: id,
  blurb: '',
  motion: null,
  sizes: const [SizeInfo('wide', 4, 2, 350, 170)],
  defaults: style,
  toggles: const [],
);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('a second accent chosen before the first is stored reaches every '
      'draft', () async {
    final engine = FakeEngine();
    final container = await fakeContainer(
      engine,
      designs: Catalog(
        fonts: catalog.fonts,
        collections: catalog.collections,
        accents: catalog.accents,
        accent: catalog.accent,
        categories: catalog.categories,
        designs: [_themed('clock.one'), _themed('clock.two')],
      ),
    );
    addTearDown(container.dispose);
    final store = container.read(storeProvider);
    for (final id in ['clock.one', 'clock.two']) {
      await store.saveDraft(id, style.copyWith(accent: catalog.accent));
    }
    final accent = container.read(accentProvider.notifier);
    const sky = Color(0xFF3AA0FF);
    const rose = Color(0xFFFF5C8A);

    await Future.wait([accent.choose(sky), accent.choose(rose)]);

    expect(container.read(accentProvider), rose);
    expect(engine.accent, rose);
    expect(store.draft('clock.one')!.accent, rose);
    expect(store.draft('clock.two')!.accent, rose);
  });
}
