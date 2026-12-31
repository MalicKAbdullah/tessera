import 'package:core_theme/core_theme.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/design/tokens.dart';
import '../../../core/motion/motion.dart';
import '../../widgets/models/catalog.dart';
import '../../widgets/models/tap_choice.dart';
import '../../widgets/providers/widget_providers.dart';
import '../../widgets/services/engine.dart';
import 'controls.dart';

/// What a tap on the widget opens: its editor, a page of the phone, or an app.
class TapControls extends ConsumerWidget {
  const TapControls({
    super.key,
    required this.target,
    required this.pages,
    required this.tap,
  });

  final EditTarget target;
  final List<PhonePageInfo> pages;
  final TapChoice? tap;

  Future<void> _pickApp(BuildContext context, WidgetRef ref) async {
    final notifier = ref.read(tapProvider(target).notifier);
    final picked = await showModalBottomSheet<InstalledApp>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (context) => const _AppPicker(),
    );
    if (picked != null) await notifier.choose(AppTap(picked.component));
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    // Listed only when needed: reading every app's name is not free.
    final apps = tap is AppTap ? ref.watch(appsProvider).valueOrNull : null;
    // A page or app the phone no longer has leaves the tap on the editor.
    final app = switch (tap) {
      AppTap(:final component) =>
        apps?.where((a) => a.component == component).firstOrNull,
      _ => null,
    };
    final page = switch (tap) {
      PageTap(:final id) => pages.where((p) => p.id == id).firstOrNull,
      _ => null,
    };
    final opensEditor =
        page == null &&
        app == null &&
        // Whether the chosen app is still there is not known until listed.
        !(tap is AppTap && apps == null);
    return Section(
      title: 'When tapped',
      child: Wrap(
        spacing: Gap.s,
        runSpacing: Gap.s,
        children: [
          ChoicePill(
            label: 'Open Tessera',
            selected: opensEditor,
            onTap: () => ref.read(tapProvider(target).notifier).choose(null),
          ),
          for (final p in pages)
            ChoicePill(
              label: p.label,
              selected: p.id == page?.id,
              onTap: () =>
                  ref.read(tapProvider(target).notifier).choose(PageTap(p.id)),
            ),
          ChoicePill(
            label: app?.label ?? 'Choose an app',
            selected: app != null,
            onTap: () => _pickApp(context, ref),
          ),
        ],
      ),
    );
  }
}

/// The installed apps by name, narrowed by what is typed.
class _AppPicker extends ConsumerStatefulWidget {
  const _AppPicker();

  @override
  ConsumerState<_AppPicker> createState() => _AppPickerState();
}

class _AppPickerState extends ConsumerState<_AppPicker> {
  String _query = '';

  @override
  Widget build(BuildContext context) {
    final apps = ref.watch(appsProvider);
    final query = _query.trim().toLowerCase();
    return Padding(
      padding: EdgeInsets.fromLTRB(
        Gap.xl,
        Gap.xl,
        Gap.xl,
        MediaQuery.viewInsetsOf(context).bottom,
      ),
      child: Column(
        children: [
          TextField(
            decoration: const InputDecoration(labelText: 'Search apps'),
            onChanged: (v) => setState(() => _query = v),
          ),
          const SizedBox(height: Gap.s),
          Expanded(
            child: apps.when(
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (e, _) => Center(child: Text('Could not list apps: $e')),
              data: (all) {
                final shown = [
                  for (final a in all)
                    if (a.label.toLowerCase().contains(query)) a,
                ];
                return ListView.builder(
                  itemCount: shown.length,
                  itemBuilder: (context, i) => _AppRow(app: shown[i]),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}

class _AppRow extends ConsumerWidget {
  const _AppRow({required this.app});
  final InstalledApp app;

  static const _icon = 40.0;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final icon = ref.watch(appIconProvider(app.component)).valueOrNull;
    final c = SuiteColors.of(context);
    return Pressable(
      scale: 0.985,
      onTap: () => Navigator.of(context).pop(app),
      child: Container(
        padding: const EdgeInsets.symmetric(vertical: Gap.s),
        decoration: BoxDecoration(
          border: Border(bottom: BorderSide(color: c.hairline)),
        ),
        child: Row(
          children: [
            SizedBox.square(
              dimension: _icon,
              child: icon == null ? null : Image.memory(icon),
            ),
            const SizedBox(width: Gap.m),
            Expanded(
              child: Text(
                app.label,
                style: Theme.of(context).textTheme.titleSmall,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
