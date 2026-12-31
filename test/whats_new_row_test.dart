import 'package:core_update/core_update.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/settings/settings_screen.dart';

import 'support/fake_app.dart';

void main() {
  testWidgets("Settings opens What's new, above the update check", (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(500, 2000);
    addTearDown(tester.view.reset);
    final container = await fakeContainer(FakeEngine());
    await tester.pumpWidget(themed(container, const SettingsScreen()));
    await tester.pumpAndSettle();

    final row = find.text("What's new");
    expect(find.text('Changes in each version'), findsOneWidget);
    expect(
      tester.getTopLeft(row).dy,
      lessThan(tester.getTopLeft(find.text('Check on open')).dy),
    );

    await tester.tap(row);
    await tester.pumpAndSettle();
    expect(find.byType(WhatsNewScreen), findsOneWidget);
    expect(find.text('Version 0.8.0'), findsOneWidget);
    expect(find.text('Version 0.7.0'), findsOneWidget);
    expect(find.text("What's new page"), findsOneWidget);
    expect(find.text('Tap actions'), findsOneWidget);
  });
}
