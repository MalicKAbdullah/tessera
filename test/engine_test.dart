import 'dart:convert';
import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/models/tap_choice.dart';
import 'package:tessera/src/features/widgets/models/widget_content.dart';
import 'package:tessera/src/features/widgets/services/engine.dart';

import 'support/fake_app.dart';

const _channel = MethodChannel('tessera/engine');

const _city = City(
  name: 'Porto',
  region: 'Portugal',
  latitude: 41.1,
  longitude: -8.6,
  zone: 'Europe/Lisbon',
);

void main() {
  final binding = TestWidgetsFlutterBinding.ensureInitialized();
  final calls = <MethodCall>[];
  late Object? Function(MethodCall) answer;

  setUp(() {
    calls.clear();
    answer = (_) => null;
    binding.defaultBinaryMessenger.setMockMethodCallHandler(_channel, (
      call,
    ) async {
      calls.add(call);
      return answer(call);
    });
  });
  tearDown(
    () =>
        binding.defaultBinaryMessenger.setMockMethodCallHandler(_channel, null),
  );

  Map<Object?, Object?> arguments() =>
      calls.last.arguments as Map<Object?, Object?>;

  test(
    'a design is rendered, bound and pinned with its style and content',
    () async {
      final engine = Engine();
      const size = SizeInfo('wide', 4, 2, 350, 170);
      answer = (call) => call.method == 'render' ? pixel : true;

      expect(await engine.render('a.b', style, size, content: empty), pixel);
      expect(arguments(), {
        'content': jsonEncode(empty.toJson()),
        'id': null,
        'design': 'a.b',
        'style': jsonEncode(style.toJson()),
        'widthDp': 350.0,
        'heightDp': 170.0,
      });
      expect(await engine.bind(7, 'a.b', style), isTrue);
      expect(arguments()['id'], 7);
      expect(await engine.setTap(7, const PageTap('alarms')), isTrue);
      expect(arguments()['tap'], jsonEncode(const PageTap('alarms').toJson()));
      expect(await engine.pin('a.b', style, size, null, null), isTrue);
      expect(arguments(), {
        'content': null,
        'tap': null,
        'design': 'a.b',
        'style': jsonEncode(style.toJson()),
        'size': 'wide',
      });
      await engine.finishConfigure('a.b', style, empty, null);
      expect(arguments()['content'], jsonEncode(empty.toJson()));
    },
  );

  test('what the engine answers is read back', () async {
    final engine = Engine();
    final content = empty.copyWith(note: 'Milk').withCity(_city);
    final answers = <String, Object?>{
      'placed': jsonEncode([
        {
          'id': 3,
          'category': 'note',
          'size': 'small',
          'bound': true,
          'design': 'note.classic',
          'style': style.toJson(),
          'tap': null,
        },
      ]),
      'apps': jsonEncode([
        {'component': 'a/.Main', 'label': 'A'},
      ]),
      'content': jsonEncode(content.toJson()),
      'pickPhotos': jsonEncode([
        {'id': 'p', 'width': 1, 'height': 2, 'date': '2026-01-02'},
      ]),
      'vault': {'dir': '/data', 'key': Uint8List(32)},
      'access': 'blocked',
      'requestAccess': 'granted',
      'canPin': true,
      'specimen': pixel,
      'photoBytes': pixel,
      'appIcon': null,
      'pickText': null,
      'pickBackground': 'abc',
      'launchTarget': {'mode': 'edit', 'id': 9},
    };
    answer = (call) => answers[call.method];

    expect((await engine.placed()).single.design, 'note.classic');
    expect((await engine.apps()).single.component, 'a/.Main');
    final read = await engine.content('note.classic', widgetId: 3);
    expect(arguments(), {'design': 'note.classic', 'id': 3});
    expect(read.toJson(), content.toJson());
    expect((await engine.pickPhotos(4)).single.id, 'p');
    expect(arguments(), {'max': 4});
    expect((await engine.vault()).dir, '/data');
    expect(await engine.access('usage'), AccessState.blocked);
    expect(await engine.requestAccess('usage'), AccessState.granted);
    expect(await engine.canPin(), isTrue);
    expect(await engine.specimen('sans', 400, 'Ag', 20, Colors.white), pixel);
    expect(arguments()['color'], 0xFFFFFFFF);
    expect(await engine.photoBytes('p'), pixel);
    expect(await engine.appIcon('a/.Main'), isNull);
    expect(await engine.pickText(), isNull);
    expect(await engine.pickBackground(), 'abc');
    expect(
      await engine.launchTarget(),
      isA<LaunchEdit>().having((t) => t.widgetId, 'widget', 9),
    );
  });

  test('the engine can report new data and where to open', () async {
    var changes = 0;
    final targets = <LaunchTarget>[];
    Engine(onDataChanged: () => changes++, onLaunchTarget: targets.add);

    Future<void> call(String method, [Object? arguments]) =>
        binding.defaultBinaryMessenger.handlePlatformMessage(
          _channel.name,
          _channel.codec.encodeMethodCall(MethodCall(method, arguments)),
          (_) {},
        );
    await call('dataChanged');
    await call('launchTarget', {'mode': 'configure', 'id': 4});
    await call('launchTarget');
    expect(changes, 1);
    expect(targets.single, isA<LaunchConfigure>());
  });

  test('the catalog is read in full', () async {
    answer = (_) => jsonEncode({
      'fonts': [
        {
          'key': 'sans',
          'label': 'Sans',
          'weights': [400],
        },
      ],
      'collections': [
        {'id': 'classic', 'label': 'Classic'},
      ],
      'accents': [
        {'label': 'Sky', 'color': 0xFF3AA0FF},
      ],
      'accent': 0xFFFFA62B,
      'categories': [
        {
          'id': 'note',
          'label': 'Note',
          'pages': [
            {'id': 'alarms', 'label': 'Alarms'},
          ],
        },
      ],
      'designs': [
        {
          'id': 'note.classic',
          'category': 'note',
          'collection': 'classic',
          'name': 'Note',
          'blurb': 'A line.',
          'motion': null,
          'takesEveryTap': true,
          'settled': ['weight'],
          'formats': ['week'],
          'asks': ['note'],
          'access': {
            'id': 'usage',
            'title': 'Usage',
            'on': null,
            'off': 'off',
            'blocked': 'blocked',
            'pitch': 'pitch',
            'points': ['one'],
          },
          'sizes': [
            {
              'id': 'small',
              'cols': 2,
              'rows': 2,
              'widthDp': 170,
              'heightDp': 170,
            },
          ],
          'defaults': style.toJson(),
          'toggles': [
            {'type': 'switch', 'key': 's', 'label': 'S', 'default': true},
            {
              'type': 'choice',
              'key': 'c',
              'label': 'C',
              'default': 'a',
              'options': [
                {'value': 'a', 'label': 'A'},
              ],
            },
          ],
        },
      ],
      'place': _city.toJson(),
      'formats': [
        {
          'type': 'choice',
          'key': 'week',
          'label': 'Week starts on',
          'default': 'sunday',
          'options': [
            {'value': 'sunday', 'label': 'Sunday'},
          ],
        },
      ],
    });

    final read = await Engine().catalog();
    final design = read.design('note.classic');
    expect(design.asks, [ContentField.note]);
    expect(design.takesEveryTap, isTrue);
    expect(design.offers(StyleControl.weight), isFalse);
    expect(design.offers(StyleControl.font), isTrue);
    expect(design.access!.points, ['one']);
    expect(design.size('small').label, '2×2');
    expect((design.toggles.first as SwitchToggle).defaultValue, isTrue);
    expect((design.toggles.last as ChoiceToggle).options, {'a': 'A'});
    expect(read.categories.single.pages.single.id, 'alarms');
    expect(read.accents.single.label, 'Sky');
    expect(design.formats, {'week'});
    expect(read.formats.single.defaultValue, 'sunday');
    expect(read.place!.toJson(), _city.toJson());
    expect(read.font('sans').weights, [400]);
    expect(read.inCategory('note'), [design]);
  });

  test('the Kotlin engine answers every call and reads every argument', () {
    const root = 'android/app/src/main/kotlin/com/malickabdullah/tessera';
    final dart = File(
      'lib/src/features/widgets/services/engine.dart',
    ).readAsStringSync();
    final kotlin = File('$root/EngineChannel.kt').readAsStringSync();

    expect(kotlin, contains('"tessera/engine"'));
    final methods = RegExp(
      r"invoke(?:Map)?Method(?:<[^(]*>)?\(\s*'(\w+)'",
    ).allMatches(dart).map((m) => m[1]!).toSet();
    expect(methods.length, greaterThan(20));
    for (final method in methods) {
      expect(kotlin, contains('"$method" ->'), reason: method);
    }
    final keys = RegExp(
      r"^\s*'(\w+)':|\{'(\w+)':",
      multiLine: true,
    ).allMatches(dart).map((m) => m[1] ?? m[2]!).toSet();
    expect(keys, containsAll(['design', 'style', 'content', 'json', 'max']));
    for (final key in keys) {
      expect(kotlin, contains('("$key")'), reason: 'argument $key');
    }
  });
}
