import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:tessera/src/core/router/app_router.dart';
import 'package:tessera/src/core/theme.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';

import 'support/fake_app.dart';

PlacedWidget _note(int id) => PlacedWidget(
  id: id,
  category: 'note',
  size: 'small',
  bound: true,
  design: 'note.classic',
  style: style,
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
  final container = await fakeContainer(engine, prefs: {'introSeen': true});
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

final _text = find.widgetWithText(TextFormField, 'Text');

void main() {
  testWidgets('editing one note leaves the other alone', (tester) async {
    final engine = FakeEngine()
      ..placedWidgets.addAll([_note(5), _note(6)])
      ..contents[5] = empty.copyWith(note: 'Milk')
      ..contents[6] = empty.copyWith(note: 'Rent');
    await _open(tester, engine, '/widget/6');
    expect(find.text('Rent'), findsOneWidget);

    await tester.enterText(_text, 'Rent, Friday');
    await tester.pump(const Duration(milliseconds: 400));

    expect(engine.contents[6]!.note, 'Rent, Friday');
    expect(engine.contents[5]!.note, 'Milk');
  });

  testWidgets('leaving right after typing still stores it', (tester) async {
    final engine = FakeEngine()..placedWidgets.addAll([_note(5), _note(6)]);
    final container = await _open(tester, engine, '/widget/5');
    await tester.enterText(_text, 'Milk');
    await tester.pumpWidget(const SizedBox());
    container.dispose();
    expect(engine.contents[5]!.note, 'Milk');
  });

  testWidgets('a widget being placed asks for its text first', (tester) async {
    final engine = FakeEngine()
      ..placedWidgets.addAll([_note(5), _note(9)])
      ..contents[5] = empty.copyWith(note: 'Milk');
    await _open(tester, engine, '/configure/9/note.classic');
    expect(find.text('Milk'), findsNothing);
    await tester.tap(find.text('Write something first'));
    expect(engine.configured, isNull);

    await tester.enterText(_text, 'Rent');
    await tester.pumpAndSettle();
    await tester.tap(find.text('Place widget'));

    expect(engine.configured!.note, 'Rent');
    // Stored by the engine only once the launcher step is confirmed.
    expect(engine.contents.containsKey(9), isFalse);
  });

  testWidgets('an open editor follows content changed elsewhere, but not over '
      'an edit on its way', (tester) async {
    final engine = FakeEngine()..placedWidgets.add(_note(5));
    final container = await _open(tester, engine, '/widget/5');
    const target = PlacedTarget('note.classic', 5, configuring: false);
    String shown() => container.read(contentProvider(target)).requireValue.note;
    Future<void> changeElsewhere(String note) async {
      engine.contents[5] = empty.copyWith(note: note);
      container.read(dataRevisionProvider.notifier).state++;
      await tester.pump(const Duration(milliseconds: 10));
      await tester.pump(const Duration(milliseconds: 10));
    }

    await changeElsewhere('One');
    expect(shown(), 'One');
    await tester.enterText(_text, 'Mine');
    await changeElsewhere('Two');
    expect(shown(), 'Mine');
    await tester.pump(const Duration(milliseconds: 400));
    expect(engine.contents[5]!.note, 'Mine');
  });
}
