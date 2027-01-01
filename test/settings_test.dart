import 'package:core_ui/core_ui.dart';
import 'package:core_update/core_update.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tessera/src/features/gallery/screens/gallery_screen.dart';
import 'package:tessera/src/features/settings/settings_providers.dart';
import 'package:tessera/src/features/settings/settings_screen.dart';
import 'package:tessera/src/features/widgets/models/catalog.dart';

import 'support/fake_app.dart';

const _update = UpdateInfo(
  version: '9.0.0',
  notes: '',
  downloadUrl: 'https://example.invalid/app.apk',
  releaseUrl: 'https://example.invalid/release',
);

const _clock = PlacedWidget(
  id: 3,
  category: 'clock',
  size: 'wide',
  bound: true,
  design: 'clock.minimal',
  style: style,
);

/// Scrolls the settings' own list to [finder]; its text fields scroll too.
Future<void> _reveal(WidgetTester tester, Finder finder) async {
  await tester.scrollUntilVisible(
    finder,
    200,
    scrollable: find.byType(Scrollable).first,
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('appearance comes first and applies at once', (tester) async {
    final container = await fakeContainer(FakeEngine());
    await tester.pumpWidget(themed(container, const SettingsScreen()));
    await tester.pumpAndSettle();

    final appearance = tester.getTopLeft(find.text('Appearance'));
    final location = tester.getTopLeft(find.text('Location'));
    expect(appearance.dy, lessThan(location.dy));
    expect(container.read(appearanceProvider).mode, ThemeMode.system);

    await tester.tap(find.text('Dark'));
    await tester.pump();
    expect(container.read(appearanceProvider).mode, ThemeMode.dark);
  });

  testWidgets('about carries the Offlyne endorsement', (tester) async {
    final container = await fakeContainer(FakeEngine());
    await tester.pumpWidget(themed(container, const SettingsScreen()));
    await tester.pumpAndSettle();
    await _reveal(tester, find.text('Licences'));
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

    await _reveal(tester, find.byType(Switch));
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

  group('the star request', () {
    const cardTitle = 'Tessera is free, with no ads or tracking.';

    Future<void> openGallery(
      WidgetTester tester, {
      bool placed = true,
      UpdateCheck update = const UpToDate(),
    }) async {
      final engine = FakeEngine();
      if (placed) engine.placedWidgets.add(_clock);
      final container = await fakeContainer(
        engine,
        prefs: {'introSeen': true},
        updates: FakeUpdateService()..next = update,
        star: fakeStar(installedAt: DateTime(2000)),
      );
      await tester.pumpWidget(themed(container, const GalleryScreen()));
      await tester.pumpAndSettle();
    }

    testWidgets('shows on the gallery with a widget placed', (tester) async {
      await openGallery(tester);
      expect(find.text(cardTitle), findsOneWidget);
    });

    testWidgets('waits until a widget is placed', (tester) async {
      await openGallery(tester, placed: false);
      expect(find.text(cardTitle), findsNothing);
    });

    testWidgets('yields to the update banner', (tester) async {
      await openGallery(tester, update: const UpdateAvailable(_update));
      expect(find.text(cardTitle), findsNothing);
      await tester.tap(find.text('Remind later'));
      await tester.pumpAndSettle();
      expect(find.text(cardTitle), findsOneWidget);
    });

    testWidgets('has a row in Settings that opens this repository', (
      tester,
    ) async {
      final opened = <Uri>[];
      final container = await fakeContainer(
        FakeEngine(),
        star: fakeStar(opened: opened),
      );
      await tester.pumpWidget(themed(container, const SettingsScreen()));
      await tester.pumpAndSettle();
      await _reveal(tester, find.text('Star on GitHub'));
      await tester.tap(find.text('Star on GitHub'));
      await tester.pumpAndSettle();
      expect(opened, [Uri.parse('https://github.com/MalicKAbdullah/tessera')]);
    });
  });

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
