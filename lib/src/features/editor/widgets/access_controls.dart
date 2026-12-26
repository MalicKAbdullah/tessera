import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/design/tokens.dart';
import '../../widgets/models/catalog.dart';
import '../../widgets/providers/widget_providers.dart';
import '../../widgets/services/engine.dart';
import 'controls.dart';

/// Explains why [access] is needed and, if the user agrees, has the system
/// ask. Opens the settings page instead once the system no longer asks.
Future<void> askForAccess(
  BuildContext context,
  WidgetRef ref,
  AccessInfo access,
) async {
  final engine = ref.read(engineProvider);
  switch (await engine.access(access.id)) {
    case AccessState.granted:
      return;
    case AccessState.blocked:
      await engine.openAccessSettings(access.id);
    case AccessState.ask:
      if (!context.mounted) return;
      final proceed = await showModalBottomSheet<bool>(
        context: context,
        showDragHandle: true,
        isScrollControlled: true,
        builder: (context) => _Rationale(access: access),
      );
      if (proceed != true) return;
      await engine.requestAccess(access.id);
      if (context.mounted) ref.invalidate(accessProvider(access.id));
  }
}

/// Where one access stands, with the button that grants it. Takes no room
/// while there is nothing to say.
class AccessControls extends ConsumerStatefulWidget {
  const AccessControls({super.key, required this.access, this.titled = true});
  final AccessInfo access;

  /// Whether it is a section of its own or sits under the option it is for.
  final bool titled;

  @override
  ConsumerState<AccessControls> createState() => _AccessControlsState();
}

class _AccessControlsState extends ConsumerState<AccessControls> {
  /// Access can change in system settings while the app is in the background.
  late final _lifecycle = AppLifecycleListener(
    onResume: () => ref.invalidate(accessProvider(widget.access.id)),
  );

  @override
  void initState() {
    super.initState();
    _lifecycle;
  }

  @override
  void dispose() {
    _lifecycle.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final info = widget.access;
    final state = ref.watch(accessProvider(info.id)).valueOrNull;
    final text = switch (state) {
      null => null,
      AccessState.granted => info.on,
      AccessState.ask => info.off,
      AccessState.blocked => info.blocked,
    };
    if (text == null) return const SizedBox.shrink();
    final granted = state == AccessState.granted;
    final row = Row(
      children: [
        Icon(
          granted ? Icons.check_circle_outline : Icons.info_outline,
          color: granted
              ? theme.colorScheme.primary
              : theme.colorScheme.onSurfaceVariant,
        ),
        const SizedBox(width: Gap.m),
        Expanded(child: Text(text, style: theme.textTheme.bodyMedium)),
        if (!granted) ...[
          const SizedBox(width: Gap.m),
          ChoicePill(
            label: state == AccessState.blocked ? 'Settings' : 'Allow',
            selected: true,
            onTap: () => askForAccess(context, ref, info),
          ),
        ],
      ],
    );
    return widget.titled
        ? Section(title: info.title, child: row)
        : Padding(
            padding: const EdgeInsets.symmetric(vertical: Gap.s),
            child: row,
          );
  }
}

class _Rationale extends StatelessWidget {
  const _Rationale({required this.access});
  final AccessInfo access;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(24, 0, 24, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(access.pitch, style: theme.textTheme.titleLarge),
            const SizedBox(height: 20),
            for (final point in access.points)
              Padding(
                padding: const EdgeInsets.only(bottom: 14),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Icon(
                      Icons.check,
                      size: 20,
                      color: theme.colorScheme.primary,
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Text(point, style: theme.textTheme.bodyMedium),
                    ),
                  ],
                ),
              ),
            const SizedBox(height: 8),
            PrimaryButton(
              onTap: () => Navigator.pop(context, true),
              child: const Text('Continue'),
            ),
            Center(
              child: QuietButton(
                label: 'Not now',
                onTap: () => Navigator.pop(context, false),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
