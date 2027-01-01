import 'package:core_star/core_star.dart';
import 'package:core_theme/core_theme.dart';
import 'package:core_ui/core_ui.dart';
import 'package:core_update/core_update.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../widgets/providers/widget_providers.dart';
import '../widgets/widgets/format_pickers.dart';
import '../widgets/widgets/location_control.dart';
import 'settings_providers.dart';

class SettingsScreen extends ConsumerWidget {
  const SettingsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final c = SuiteColors.of(context);
    final version = ref.watch(appVersionProvider).valueOrNull;
    return Scaffold(
      appBar: AppBar(title: const Text('Settings')),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.gutter,
          AppSpacing.sm,
          AppSpacing.gutter,
          AppSpacing.xl,
        ),
        children: [
          RowGroup(
            children: [
              AppearanceSetting(controller: ref.watch(appearanceProvider)),
            ],
          ),
          const _Gap(),
          const SectionHeader(title: 'Location'),
          const _Card(child: _AppPlace()),
          const _Gap(),
          const SectionHeader(title: 'Formats'),
          Padding(
            padding: const EdgeInsets.only(bottom: AppSpacing.sm),
            child: Text(
              'Used by every widget, unless you change one in its own settings',
              style: AppTextStyles.bodySmall.copyWith(color: c.textSecondary),
            ),
          ),
          const _Card(child: _AppFormats()),
          const _Gap(),
          const SectionHeader(title: 'Updates and about'),
          RowGroup(
            children: [
              SettingsTile(
                icon: Icons.new_releases_outlined,
                title: "What's new",
                subtitle: 'Changes in each version',
                onTap: () => openWhatsNew(context, whatsNewAsset),
              ),
              const UpdateTiles(),
            ],
          ),
          const SizedBox(height: AppSpacing.smd),
          VaultCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    const SuiteAppIcon(app: SuiteApp.tessera, size: 44),
                    const SizedBox(width: AppSpacing.smd),
                    Expanded(
                      child: Text(
                        'Tessera',
                        style: AppTextStyles.h3.copyWith(color: c.textPrimary),
                      ),
                    ),
                    if (version != null)
                      Text(
                        'v$version',
                        style: AppTextStyles.numberSmall.copyWith(
                          color: c.textSecondary,
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: AppSpacing.md),
                Text(
                  'Your widgets, photos and notes stay on this device. The '
                  'app goes online only for weather forecasts, place '
                  'searches and the optional update check. Your location is '
                  'used only when you tap Use my location, and again when you '
                  'open Tessera while it is your app\'s place. It is rounded '
                  'to about 1 km and sent only to the weather service.',
                  style: AppTextStyles.bodySmall.copyWith(
                    color: c.textSecondary,
                  ),
                ),
                const SizedBox(height: AppSpacing.md),
                const SuiteEndorsement(),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.smd),
          RowGroup(
            children: [
              SettingsTile(
                icon: Icons.description_outlined,
                title: 'Licences',
                subtitle: 'Open-source software and widget typefaces',
                onTap: () => showLicensePage(
                  context: context,
                  applicationName: 'Tessera',
                  applicationVersion: version,
                  applicationIcon: const Padding(
                    padding: EdgeInsets.all(AppSpacing.md),
                    child: SuiteAppIcon(app: SuiteApp.tessera, size: 48),
                  ),
                ),
              ),
              StarTile(prompt: ref.watch(starPromptProvider)),
            ],
          ),
        ],
      ),
    );
  }
}

/// Controls in the card the settings' rows sit in.
class _Card extends StatelessWidget {
  const _Card({required this.child});
  final Widget child;

  @override
  Widget build(BuildContext context) => RowGroup(
    children: [
      Padding(padding: const EdgeInsets.all(AppSpacing.md), child: child),
    ],
  );
}

class _AppPlace extends ConsumerWidget {
  const _AppPlace();

  @override
  Widget build(BuildContext context, WidgetRef ref) => LocationControl(
    place: ref.watch(appPlaceProvider),
    onPicked: ref.read(appPlaceProvider.notifier).choose,
    onRenamed: ref.read(appPlaceProvider.notifier).rename,
  );
}

class _AppFormats extends ConsumerWidget {
  const _AppFormats();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final chosen = ref.watch(formatsProvider);
    return FormatPickers(
      formats: ref.watch(catalogProvider).formats,
      selected: (f) => chosen[f.key]!,
      onSelected: (f, v) => ref.read(formatsProvider.notifier).choose(f.key, v),
    );
  }
}

/// Space before a section header.
class _Gap extends StatelessWidget {
  const _Gap();

  @override
  Widget build(BuildContext context) => const SizedBox(height: AppSpacing.mdl);
}

/// "Check on open" and a manual "Check now", backed by core_update.
class UpdateTiles extends ConsumerStatefulWidget {
  const UpdateTiles({super.key});

  @override
  ConsumerState<UpdateTiles> createState() => UpdateTilesState();
}

class UpdateTilesState extends ConsumerState<UpdateTiles> {
  bool _checking = false;

  Future<void> _checkNow() async {
    setState(() => _checking = true);
    final service = ref.read(updateServiceProvider);
    final result = await service.check();
    if (!mounted) return;
    setState(() => _checking = false);
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(updateCheckMessage(result)),
        action: switch (result) {
          UpdateAvailable(:final info) => SnackBarAction(
            label: 'Update',
            onPressed: () => service.openDownload(info),
          ),
          UpToDate() || UpdateCheckFailed() => null,
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) => Column(
    mainAxisSize: MainAxisSize.min,
    children: [
      SettingsTile(
        icon: Icons.system_update_alt,
        title: 'Check on open',
        subtitle: 'Asks GitHub for a newer release',
        showChevron: false,
        trailing: Switch(
          value: ref.watch(updateAutoCheckProvider),
          onChanged: (on) => setUpdateAutoCheck(ref, on),
        ),
      ),
      const Divider(height: 1, indent: 68),
      SettingsTile(
        icon: Icons.refresh,
        title: 'Check now',
        trailing: _checking
            ? const SizedBox(
                width: 18,
                height: 18,
                child: CircularProgressIndicator(strokeWidth: 2),
              )
            : null,
        onTap: _checking ? null : _checkNow,
      ),
    ],
  );
}
