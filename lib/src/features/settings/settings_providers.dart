import 'package:core_star/core_star.dart';
import 'package:core_theme/core_theme.dart';
import 'package:core_update/core_update.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:package_info_plus/package_info_plus.dart';

import '../widgets/providers/widget_providers.dart';

/// Loaded before `runApp` (see main) so the first frame has the right theme.
final appearanceProvider = Provider<AppearanceController>(
  (ref) => throw StateError('appearanceProvider not overridden'),
);

final appVersionProvider = FutureProvider<String>(
  (ref) async => (await PackageInfo.fromPlatform()).version,
);

/// The history of what changed, shipped in the app.
const whatsNewAsset = 'assets/whats_new.md';

final updateServiceProvider = Provider<IUpdateService>(
  (ref) => GithubUpdateService(owner: 'MalicKAbdullah', repo: 'tessera'),
);

/// Whether the gallery asks GitHub for a newer release on open. On by
/// default; the update check is the app's only call that is not widget data.
final updateAutoCheckProvider = Provider<bool>(
  (ref) => ref.watch(storeProvider).updateAutoCheck,
);

Future<void> setUpdateAutoCheck(WidgetRef ref, bool on) async {
  await ref.read(storeProvider).setUpdateAutoCheck(on);
  ref.invalidate(updateAutoCheckProvider);
}

/// The pending update; null when the check is off or found no new release.
/// A failed automatic check stays silent: only "Check now" reports why.
final updateCheckProvider = FutureProvider<UpdateInfo?>((ref) async {
  if (!ref.watch(updateAutoCheckProvider)) return null;
  return switch (await ref.watch(updateServiceProvider).check()) {
    UpdateAvailable(:final info) => info,
    UpToDate() || UpdateCheckFailed() => null,
  };
});

/// The update banner was dismissed for this session.
final updateDismissedProvider = StateProvider<bool>((ref) => false);

/// The quiet request for a GitHub star (core_star).
final starPromptProvider = Provider<StarPrompt>((ref) {
  final prompt = StarPrompt(
    const StarProject(
      appName: 'Tessera',
      owner: 'MalicKAbdullah',
      repo: 'tessera',
    ),
  );
  ref.onDispose(prompt.dispose);
  return prompt;
});

/// Whether Tessera is doing its job and the gallery has nothing else to say:
/// a widget is on the home screen and no update banner shows. False while
/// either is still being read.
final starReadyProvider = Provider<bool>((ref) {
  final placed = ref.watch(placedProvider).valueOrNull;
  final update = ref.watch(updateCheckProvider);
  final dismissed = ref.watch(updateDismissedProvider);
  return placed != null &&
      placed.isNotEmpty &&
      // While the check is still out, its banner may yet take the place.
      !update.isLoading &&
      (update.valueOrNull == null || dismissed);
});
