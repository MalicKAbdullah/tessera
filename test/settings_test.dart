import 'package:core_ui/core_ui.dart';
import 'package:core_update/core_update.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/gallery/screens/gallery_screen.dart';
import 'package:tessera/src/features/settings/settings_providers.dart';
import 'package:tessera/src/features/settings/settings_screen.dart';

import 'support/fake_app.dart';

const _update = UpdateInfo(
  version: '9.0.0',
  notes: '',
  downloadUrl: 'https://example.invalid/app.apk',
  releaseUrl: 'https://example.invalid/release',
);

void main() {
  testWidgets('appearance comes first and applies at once', (tester) async {
    final container = await fakeContainer(FakeEngine());
    await tester.pumpWidget(themed(container, const SettingsScreen()));
    await tester.pumpAndSettle();

    final appearance = tester.getTopLeft(find.text('Appearance'));
    final updates = tester.getTopLeft(find.text('Updates'));
    expect(appearance.dy, lessThan(updates.dy));
    expect(container.read(appearanceProvider).mode, ThemeMode.system);

    await tester.tap(find.text('Dark'));
    await tester.pump();
    expect(container.read(appearanceProvider).mode, ThemeMode.dark);
  });

  testWidgets('about carries the Offlyne endorsement', (tester) async {
    final container = await fakeContainer(FakeEngine());
    await tester.pumpWidget(themed(container, const SettingsScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(find.text('Licences'), 200);
    expect(find.byType(SuiteEndorsement), findsOneWidget);
    expect(find.text('v0.2.1'), findsOneWidget);
  });

  testWidgets('turning off the update check stops it', (tester) async {
    final container = await fakeContainer(
      FakeEngine(),
      updates: FakeUpdateService()..next = const UpdateAvailable(_update),
    );
    await tester.pumpWidget(themed(container, const SettingsScreen()));
    await tester.pumpAndSettle();
    expect(await container.read(updateCheckProvider.future), isNotNull);

    await tester.tap(find.byType(Switch));
    await tester.pumpAndSettle();
    expect(container.read(updateAutoCheckProvider), isFalse);
    expect(await container.read(updateCheckProvider.future), isNull);
  });

  testWidgets('the gallery offers a newer release until dismissed', (
    tester,
  ) async {
    final container = await fakeContainer(
      FakeEngine(),
      prefs: {'introSeen': true},
      updates: FakeUpdateService()..next = const UpdateAvailable(_update),
    );
    await tester.pumpWidget(themed(container, const GalleryScreen()));
    await tester.pumpAndSettle();
    expect(find.byType(UpdateBanner), findsOneWidget);

    await tester.tap(find.text('Remind later'));
    await tester.pumpAndSettle();
    expect(find.byType(UpdateBanner), findsNothing);
  });

  testWidgets('the launcher configure flow shows no update banner', (
    tester,
  ) async {
    final container = await fakeContainer(
      FakeEngine(),
      updates: FakeUpdateService()..next = const UpdateAvailable(_update),
    );
    await tester.pumpWidget(
      themed(container, const GalleryScreen(configuring: 7)),
    );
    await tester.pumpAndSettle();
    expect(find.byType(UpdateBanner), findsNothing);
  });

  for (final result in <UpdateCheck>[
    const UpToDate(),
    const UpdateCheckFailed('No internet connection.'),
  ]) {
    testWidgets('the gallery shows no banner on ${result.runtimeType}', (
      tester,
    ) async {
      final container = await fakeContainer(
        FakeEngine(),
        prefs: {'introSeen': true},
        updates: FakeUpdateService()..next = result,
      );
      await tester.pumpWidget(themed(container, const GalleryScreen()));
      await tester.pumpAndSettle();
      expect(find.byType(UpdateBanner), findsNothing);
      expect(find.byType(SnackBar), findsNothing);
    });
  }

  group('Check now', () {
    Future<FakeUpdateService> tapCheckNow(
      WidgetTester tester,
      UpdateCheck result,
    ) async {
      final updates = FakeUpdateService()..next = result;
      final container = await fakeContainer(FakeEngine(), updates: updates);
      await tester.pumpWidget(
        themed(container, const Scaffold(body: UpdateTiles())),
      );
      await tester.tap(find.text('Check now'));
      await tester.pump();
      await tester.pump(const Duration(seconds: 1));
      return updates;
    }

    testWidgets('says the app is up to date', (tester) async {
      await tapCheckNow(tester, const UpToDate());
      expect(find.text("You're on the latest version."), findsOneWidget);
    });

    testWidgets('shows why the check failed', (tester) async {
      await tapCheckNow(
        tester,
        const UpdateCheckFailed('No internet connection.'),
      );
      expect(
        find.text("Couldn't check for updates. No internet connection."),
        findsOneWidget,
      );
      expect(find.text('Update'), findsNothing);
    });

    testWidgets('offers to install an available update', (tester) async {
      final updates = await tapCheckNow(tester, const UpdateAvailable(_update));
      expect(find.text('Version 9.0.0 is available.'), findsOneWidget);
      await tester.tap(find.text('Update'));
      expect(updates.opened, [_update]);
    });
  });
}
