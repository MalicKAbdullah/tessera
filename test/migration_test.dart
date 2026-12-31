import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:tessera/src/features/widgets/data/tessera_store.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/services/migration.dart';

import 'support/fake_app.dart';

DesignInfo _design(String id) => DesignInfo(
  id: id,
  category: id.split('.').first,
  collection: 'classic',
  name: id,
  blurb: '',
  motion: null,
  sizes: const [SizeInfo('wide', 4, 2, 350, 170)],
  defaults: style,
  toggles: const [],
);

final _catalog = Catalog(
  fonts: catalog.fonts,
  collections: catalog.collections,
  accents: catalog.accents,
  accent: catalog.accent,
  categories: catalog.categories,
  designs: [for (final id in legacyDesigns.values) _design(id)],
);

PlacedWidget _widget(
  int id,
  String category, {
  bool bound = false,
  String size = 'wide',
}) => PlacedWidget(
  id: id,
  category: category,
  size: size,
  bound: bound,
  design: legacyDesigns[category]!,
  style: style,
);

const _v1 = {
  'weight': 'medium',
  'scale': 1.2,
  'text': 0xFF112233,
  'accent': 0xFF445566,
  'background': 0xFF000000,
  'opacity': 0.5,
  'radius': 12,
};

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late SharedPreferences prefs;
  late TesseraStore store;
  late FakeEngine engine;

  Future<void> start(Map<String, Object> saved) async {
    SharedPreferences.setMockInitialValues(saved);
    prefs = await SharedPreferences.getInstance();
    store = await TesseraStore.open(prefs, MemoryDocuments());
    engine = FakeEngine();
  }

  test(
    'v0.1 widgets and styles move to their successor designs, once',
    () async {
      await start({'style.clock': jsonEncode(_v1)});
      engine.placedWidgets.addAll([
        _widget(1, 'clock'),
        _widget(2, 'note'),
        _widget(3, 'clock', bound: true),
        _widget(4, 'clock', size: 'tall'),
      ]);

      await migrateFromV1(store, engine, _catalog);

      final draft = store.draft('clock.minimal')!;
      expect(draft.weight, 500);
      expect(draft.scale, 1.2);
      expect(store.draft('note.classic'), isNull);
      expect(
        [for (final (id, design, s) in engine.binds) (id, design, s)],
        [(1, 'clock.minimal', draft), (2, 'note.classic', style)],
      );
      expect(prefs.getString('style.clock'), isNull);
      expect(store.migrated, isTrue);

      await migrateFromV1(store, engine, _catalog);
      expect(engine.binds, hasLength(2));
    },
  );

  test('a migration that fails part way runs again', () async {
    await start({'style.clock': jsonEncode(_v1)});
    final broken = Catalog(
      fonts: catalog.fonts,
      collections: catalog.collections,
      accents: catalog.accents,
      accent: catalog.accent,
      categories: catalog.categories,
      designs: [_design('clock.minimal')],
    );
    await expectLater(migrateFromV1(store, engine, broken), throwsStateError);
    expect(store.migrated, isFalse);

    await migrateFromV1(store, engine, _catalog);
    expect(store.migrated, isTrue);
    expect(store.draft('clock.minimal')!.weight, 500);
  });
}
