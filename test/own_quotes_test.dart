import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/widgets/models/tap_choice.dart';
import 'package:tessera/src/features/widgets/models/widget_content.dart';

import 'support/fake_app.dart';

Uint8List _bytes(String text) => Uint8List.fromList(utf8.encode(text));

void main() {
  test('one quote per line, the author after the last bar', () {
    expect(
      parseQuotes(
        'Stay curious\r\n\n  Less, but better | Dieter Rams  \n'
        '"Not this" - nor that\n| nobody\nA | B | C\nOpen |',
      ),
      const [
        OwnQuote('Stay curious'),
        OwnQuote('Less, but better', 'Dieter Rams'),
        OwnQuote('"Not this" - nor that'),
        OwnQuote('A | B', 'C'),
        OwnQuote('Open'),
      ],
    );
  });

  test('quotes written out read back the same', () {
    const quotes = [
      OwnQuote('a | b'),
      OwnQuote('c | d', 'E'),
      OwnQuote('صبر', 'Rumi'),
    ];
    expect(parseQuotes(formatQuotes(quotes)), quotes);
  });

  test('a file may start with a byte order mark', () {
    expect(quotesFromFile(_bytes('\uFEFFHello')), const [OwnQuote('Hello')]);
  });

  test('a file that is not text or holds no quote says so', () {
    Matcher says(String message) =>
        throwsA(isA<FormatException>().having((e) => e.message, 'm', message));
    const notText = 'That file is not UTF-8 text';
    expect(
      () => quotesFromFile(Uint8List.fromList([0xC3, 0x28])),
      says(notText),
    );
    expect(() => quotesFromFile(_bytes('a\u0000b')), says(notText));
    expect(
      () => quotesFromFile(_bytes('\n  \n| who')),
      says('That file holds no quote'),
    );
  });

  test('only own quotes can leave the button waiting', () {
    expect(ContentField.quotes.isIn(empty), isTrue);
    final own = empty.copyWith(ownQuotes: true);
    expect(ContentField.quotes.isIn(own), isFalse);
    expect(
      ContentField.quotes.isIn(own.copyWith(quotes: const [OwnQuote('x')])),
      isTrue,
    );
  });

  test('content saved without quotes still loads, and quotes round-trip', () {
    final old = empty.toJson()
      ..remove('ownQuotes')
      ..remove('quotes');
    final loaded = WidgetContent.fromJson(
      jsonDecode(jsonEncode(old)) as Map<String, dynamic>,
    );
    expect(loaded.ownQuotes, isFalse);
    expect(loaded.quotes, isEmpty);
    final own = empty.copyWith(
      ownQuotes: true,
      quotes: const [OwnQuote('x', 'y')],
    );
    final back = WidgetContent.fromJson(
      jsonDecode(jsonEncode(own.toJson())) as Map<String, dynamic>,
    );
    expect(back.ownQuotes, isTrue);
    expect(back.quotes, own.quotes);
  });

  test('a tap choice round-trips, and none is the editor', () {
    for (final tap in const [PageTap('battery'), AppTap('a.b/a.b.Main')]) {
      expect(
        TapChoice.fromJson(
          jsonDecode(jsonEncode(tap.toJson())) as Map<String, dynamic>,
        ),
        tap,
      );
    }
    expect(TapChoice.fromJson(null), isNull);
  });
}
