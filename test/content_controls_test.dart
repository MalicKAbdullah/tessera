import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:intl/intl.dart';
import 'package:tessera/src/core/router/app_router.dart';
import 'package:tessera/src/core/theme.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/models/photo_album.dart';
import 'package:tessera/src/features/widgets/models/widget_content.dart';
import 'package:tessera/src/features/widgets/services/engine.dart';
import 'package:tessera/src/features/widgets/services/weather_service.dart';

import 'support/fake_app.dart';

/// A catalog whose one design asks for [fields].
Catalog _asking(String category, List<ContentField> fields) => Catalog(
  fonts: catalog.fonts,
  collections: catalog.collections,
  accents: catalog.accents,
  accent: catalog.accent,
  categories: [CategoryInfo(category, 'Kind')],
  designs: [
    DesignInfo(
      id: '$category.design',
      category: category,
      collection: 'classic',
      name: 'Design',
      blurb: '',
      motion: null,
      sizes: const [SizeInfo('wide', 4, 2, 350, 170)],
      defaults: style,
      toggles: const [],
      asks: fields,
    ),
  ],
);

/// The editor of placed widget 1, holding [content].
Future<FakeEngine> _open(
  WidgetTester tester,
  String category,
  List<ContentField> fields, {
  WidgetContent content = empty,
  WeatherService? weather,
  FakeEngine? engine,
}) async {
  tester.view
    ..physicalSize = const Size(420, 3200)
    ..devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final fake = engine ?? FakeEngine();
  fake
    ..contents[1] = content
    ..placedWidgets.add(
      PlacedWidget(
        id: 1,
        category: category,
        size: 'wide',
        bound: true,
        design: '$category.design',
        style: style,
      ),
    );
  final container = await fakeContainer(
    fake,
    prefs: {'introSeen': true},
    designs: _asking(category, fields),
    weather: weather,
  );
  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: MaterialApp.router(
        theme: tesseraTheme(Brightness.light),
        routerConfig: createRouter(initialLocation: '/widget/1'),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return fake;
}

/// Past the pause after which an edit is stored.
Future<void> _stored(WidgetTester tester) =>
    tester.pump(const Duration(milliseconds: 400));

Future<void> _tap(WidgetTester tester, Finder finder) async {
  await tester.ensureVisible(finder);
  await tester.pumpAndSettle();
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

Finder _field(String label) => find.widgetWithText(TextField, label);

Future<void> _pickDay(WidgetTester tester, String day) async {
  await tester.tap(find.text(day));
  await tester.tap(find.text('OK'));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('checklist items are added, ticked and removed', (tester) async {
    final engine = await _open(
      tester,
      'note',
      [ContentField.checklist],
      content: empty.copyWith(
        checklist: const [ChecklistItem(text: 'Milk', done: true)],
      ),
    );
    await tester.enterText(_field('New item'), '  Bread ');
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.enterText(_field('New item'), 'Eggs');
    await _tap(tester, find.bySemanticsLabel('Add'));
    await tester.enterText(_field('New item'), '   ');
    await _tap(tester, find.bySemanticsLabel('Add'));
    await _tap(tester, find.text('Bread'));
    await _tap(tester, find.bySemanticsLabel('Remove').first);
    await _stored(tester);

    final items = engine.contents[1]!.checklist;
    expect(
      [for (final i in items) (i.text, i.done)],
      [('Bread', true), ('Eggs', false)],
    );
  });

  testWidgets('further dates need a title and a day, and can be removed', (
    tester,
  ) async {
    final today = DateTime.now();
    final engine = await _open(
      tester,
      'countdown',
      [ContentField.events],
      content: empty.copyWith(
        events: [CountdownEvent(title: 'Trip', date: DateTime(2027, 3, 5))],
      ),
    );
    await tester.enterText(_field('Event'), 'Exam');
    await _tap(tester, find.text('Add'));
    expect(find.text('Exam'), findsOneWidget, reason: 'still in the field');

    await _tap(tester, find.text('Pick date'));
    await _pickDay(tester, '15');
    await _tap(tester, find.text('Add'));
    await _stored(tester);
    var events = engine.contents[1]!.events;
    expect([for (final e in events) e.title], ['Trip', 'Exam']);
    expect(events.last.date, DateTime(today.year, today.month, 15));
    expect(find.text('Pick date'), findsOneWidget);

    await _tap(tester, find.bySemanticsLabel('Remove').first);
    await _stored(tester);
    events = engine.contents[1]!.events;
    expect([for (final e in events) e.title], ['Exam']);
  });

  testWidgets('the countdown takes a title and a day, and starts today', (
    tester,
  ) async {
    final today = DateUtils.dateOnly(DateTime.now());
    final engine = await _open(tester, 'countdown', [ContentField.date]);
    await tester.enterText(_field('Title'), 'Holiday');
    await _tap(tester, find.text('Choose'));
    await tester.tap(find.text('Cancel'));
    await tester.pumpAndSettle();
    expect(find.text('Choose'), findsOneWidget);

    await _tap(tester, find.text('Choose'));
    await _pickDay(tester, '15');
    await _stored(tester);

    final content = engine.contents[1]!;
    final day = DateTime(today.year, today.month, 15);
    expect(content.countdownTitle, 'Holiday');
    expect(content.countdownDate, day);
    expect(content.countdownStart, today);
    expect(find.text(DateFormat('d MMM y').format(day)), findsOneWidget);
  });

  testWidgets('a note and its attribution are stored', (tester) async {
    final engine = await _open(tester, 'note', [ContentField.note]);
    await tester.enterText(_field('Text'), 'Stay curious');
    await tester.enterText(_field('Attribution (optional)'), 'Me');
    await _stored(tester);
    expect(engine.contents[1]!.note, 'Stay curious');
    expect(engine.contents[1]!.noteAuthor, 'Me');
  });

  group('location', () {
    http.Response places(String name) => http.Response(
      jsonEncode({
        'results': [
          {
            'name': name,
            'admin1': 'Region',
            'country': 'Land',
            'latitude': 1.5,
            'longitude': 2,
            'timezone': 'Europe/Lisbon',
          },
        ],
      }),
      200,
    );

    Future<FakeEngine> openWith(
      WidgetTester tester,
      FutureOr<http.Response> Function(String query) answer, {
      WidgetContent content = empty,
    }) => _open(
      tester,
      'weather',
      [ContentField.city],
      content: content,
      weather: WeatherService(
        MockClient((r) async => answer(r.url.queryParameters['name']!)),
      ),
    );

    Future<void> search(WidgetTester tester, String query) async {
      await tester.enterText(find.byType(TextField).first, query);
      await tester.pump(const Duration(milliseconds: 500));
      await tester.pumpAndSettle();
    }

    const lahore = City(
      name: 'Lahore',
      region: 'Punjab, Pakistan',
      latitude: 31.55,
      longitude: 74.34,
      zone: 'Asia/Karachi',
    );

    testWidgets('with no app place, the first pick becomes it and the widget '
        'follows', (tester) async {
      final engine = await openWith(tester, places);
      expect(find.textContaining('Same as app'), findsNothing);
      await search(tester, 'Porto');
      await _tap(tester, find.text('Region, Land'));
      await _stored(tester);

      expect(engine.appPlace!.name, 'Porto');
      expect(engine.contents[1]!.city, isNull);
      expect(find.text('Same as app (Porto)'), findsOneWidget);
    });

    testWidgets('a widget takes a place of its own and gives it up again', (
      tester,
    ) async {
      final engine = FakeEngine()..appPlace = lahore;
      await _open(
        tester,
        'weather',
        [ContentField.city],
        engine: engine,
        weather: WeatherService(
          MockClient((r) async => places(r.url.queryParameters['name']!)),
        ),
      );
      expect(find.text('Same as app (Lahore)'), findsOneWidget);
      expect(find.byType(TextField), findsNothing);
      await _tap(tester, find.text('Another place'));
      await search(tester, 'Porto');
      await _tap(tester, find.text('Region, Land'));
      await _stored(tester);

      final city = engine.contents[1]!.city!;
      expect((city.name, city.zone), ('Porto', 'Europe/Lisbon'));
      expect(engine.forecasts.single.name, 'Porto');
      expect(engine.appPlace, lahore);
      await _tap(tester, find.bySemanticsLabel('Refresh weather'));
      expect(engine.forecasts, hasLength(2));

      await _tap(tester, find.text('Same as app (Lahore)'));
      await _stored(tester);
      expect(engine.contents[1]!.city, isNull);
    });

    testWidgets('a search with no match or no connection says so', (
      tester,
    ) async {
      await openWith(tester, (q) {
        if (q == 'Offline') throw http.ClientException('unreachable');
        return http.Response('{}', 200);
      });
      await search(tester, 'Nowhere');
      expect(find.text('No place found for "Nowhere".'), findsOneWidget);
      await search(tester, 'Offline');
      expect(
        find.text('No connection. Check the internet and try again.'),
        findsOneWidget,
      );
      await search(tester, '');
      expect(find.textContaining('No connection'), findsNothing);
    });

    testWidgets('the phone\'s place can be used and renamed', (tester) async {
      final engine = await openWith(tester, places);
      await _tap(tester, find.text('Use my location'));
      await _stored(tester);
      expect(engine.appPlace!.fromPhone, isTrue);
      expect(engine.appPlace!.name, 'My location');
    });

    testWidgets('each refusal says why and offers the way on', (tester) async {
      final engine = await openWith(tester, places);
      Future<void> ask(LocateStatus status, String words) async {
        engine.located = status;
        await _tap(tester, find.text('Use my location'));
        expect(find.textContaining(words), findsOneWidget);
        expect(engine.appPlace, isNull);
      }

      await ask(LocateStatus.denied, 'needs your approximate location');
      engine.located = LocateStatus.denied;
      await _tap(tester, find.text('Ask again'));
      expect(engine.locateNames, hasLength(2));
      await ask(LocateStatus.blocked, 'not allowed for Tessera');
      await _tap(tester, find.text('Open app settings'));
      await ask(LocateStatus.off, 'switched off');
      await _tap(tester, find.text('Open location settings'));
      expect(engine.opened, ['app', 'location']);
      await ask(LocateStatus.noFix, 'in time');
      engine.located = LocateStatus.found;
      await _tap(tester, find.text('Try again'));
      expect(engine.appPlace!.name, 'My location');
      await _stored(tester);
    });

    testWidgets('a failed search says why', (tester) async {
      await openWith(tester, (_) => http.Response('', 503));
      await search(tester, 'Porto');
      expect(find.text('City search failed (503)'), findsOneWidget);
    });

    testWidgets('a slow answer to an earlier search changes nothing', (
      tester,
    ) async {
      final slow = Completer<http.Response>();
      await openWith(tester, (q) => q == 'Por' ? slow.future : places('Porto'));
      await search(tester, 'Por');
      await search(tester, 'Porto');
      slow.complete(places('Portland'));
      await tester.pumpAndSettle();
      expect(find.text('Portland'), findsNothing);
      expect(find.text('Porto'), findsNWidgets(2), reason: 'field and result');
    });

    testWidgets('an answer after the search was cleared shows nothing', (
      tester,
    ) async {
      final slow = Completer<http.Response>();
      await openWith(tester, (_) => slow.future);
      await search(tester, 'Por');
      await search(tester, '');
      slow.complete(places('Portland'));
      await tester.pumpAndSettle();
      expect(find.text('Portland'), findsNothing);
    });
  });

  group('photos', () {
    AlbumPhoto photo(String id) =>
        AlbumPhoto(id: id, width: 3, height: 4, date: DateTime(2026, 1, 2));

    WidgetContent holding(List<String> ids) => empty.copyWith(
      album: PhotoAlbum(
        photos: [for (final id in ids) photo(id)],
        caption: '',
        max: 3,
      ),
    );

    testWidgets('picks go to the front of the album, which asks for no more '
        'than it has room for', (tester) async {
      final engine = FakeEngine()..photos = [photo('c'), photo('b')];
      await _open(
        tester,
        'photo',
        [ContentField.photos],
        content: holding(['a']),
        engine: engine,
      );
      expect(find.text('1 of 3'), findsOneWidget);
      await _tap(tester, find.bySemanticsLabel('Add photos'));
      await _stored(tester);

      expect(engine.photosAsked, [2]);
      expect(
        [for (final p in engine.contents[1]!.album.photos) p.id],
        ['c', 'b', 'a'],
      );
      expect(find.text('3 of 3'), findsOneWidget);
      expect(find.bySemanticsLabel('Add photos'), findsNothing);
    });

    testWidgets('a photo is removed and a caption set', (tester) async {
      final engine = await _open(tester, 'photo', [
        ContentField.photos,
      ], content: holding(['a', 'b']));
      await _tap(tester, find.byIcon(Icons.close).first);
      await tester.enterText(_field('Caption (optional)'), ' Lisbon ');
      await _stored(tester);

      final album = engine.contents[1]!.album;
      expect([for (final p in album.photos) p.id], ['b']);
      expect(album.caption, 'Lisbon');
    });

    testWidgets('a cancelled pick changes nothing', (tester) async {
      final engine = await _open(tester, 'photo', [ContentField.photos]);
      await _tap(tester, find.bySemanticsLabel('Add photos'));
      await _stored(tester);
      expect(engine.contents[1], same(empty));
    });
  });
}
