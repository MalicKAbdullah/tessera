import 'dart:async';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';
import 'package:tessera/src/features/widgets/models/widget_content.dart';
import 'package:tessera/src/features/widgets/models/widget_style.dart';
import 'package:tessera/src/features/widgets/providers/widget_providers.dart';
import 'package:tessera/src/features/widgets/widgets/native_preview.dart';

import 'support/fake_app.dart';

/// Draws only when told to, and remembers the text size of every drawing.
class _SlowEngine extends FakeEngine {
  final List<double> scales = [];
  final List<Completer<Uint8List>> _pending = [];

  @override
  Future<Uint8List> render(
    String design,
    WidgetStyle style,
    SizeInfo size, {
    WidgetContent? content,
    int? widgetId,
  }) {
    scales.add(style.scale);
    _pending.add(Completer());
    return _pending.last.future;
  }

  void finish() => _pending.removeAt(0).complete(Uint8List.fromList(pixel));
  void fail() => _pending.removeAt(0).completeError(StateError('no drawing'));
  int get underWay => _pending.length;
}

void main() {
  late _SlowEngine engine;
  late ProviderContainer container;
  late WidgetStyle style;
  late DesignInfo design;

  setUp(() async {
    engine = _SlowEngine();
    container = await fakeContainer(engine);
    // Past its first event, which would have the first preview drawn twice.
    container.listen(minuteProvider, (_, _) {});
    await pumpEventQueue();
    design = container.read(catalogProvider).design('clock.minimal');
    style = design.defaults;
  });

  Future<void> show(WidgetTester tester, double scale, {bool under = false}) =>
      tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: MaterialApp(
            home: TickerMode(
              enabled: !under,
              child: NativePreview(
                design: design.id,
                style: style.copyWith(scale: scale),
                size: design.sizes.first,
                width: 100,
              ),
            ),
          ),
        ),
      );

  testWidgets('a drag draws one at a time and ends on the last value', (
    tester,
  ) async {
    await show(tester, 1);
    for (final scale in [1.01, 1.02, 1.03, 1.04]) {
      await show(tester, scale);
      expect(engine.underWay, 1);
    }
    expect(engine.scales, [1]);

    engine.finish();
    await tester.pump();
    await tester.pump();
    expect(find.byType(Image), findsOneWidget);
    expect(engine.scales, [1, 1.04]);

    engine.finish();
    await tester.pumpAndSettle();
    expect(engine.scales, [1, 1.04]);
    expect(engine.underWay, 0);
  });

  testWidgets('a drawing that fails does not hold up the next', (tester) async {
    await show(tester, 1);
    await show(tester, 1.1);
    engine.fail();
    await tester.pump();
    await tester.pump();
    expect(engine.scales, [1, 1.1]);
    engine.finish();
    await tester.pumpAndSettle();
  });

  testWidgets('a preview under another screen waits for the edits to rest', (
    tester,
  ) async {
    await show(tester, 1);
    engine.finish();
    await tester.pumpAndSettle();
    for (final scale in [1.01, 1.02, 1.03]) {
      await show(tester, scale, under: true);
      await tester.pump(const Duration(milliseconds: 100));
    }
    expect(engine.scales, [1]);

    await tester.pump(const Duration(milliseconds: 400));
    expect(engine.scales, [1, 1.03]);
    engine.finish();
    await tester.pumpAndSettle();
  });

  testWidgets('coming back to a waiting preview draws it at once', (
    tester,
  ) async {
    await show(tester, 1);
    engine.finish();
    await tester.pumpAndSettle();
    await show(tester, 1.2, under: true);
    await show(tester, 1.2);
    expect(engine.scales, [1, 1.2]);
    engine.finish();
    await tester.pumpAndSettle();
  });
}
