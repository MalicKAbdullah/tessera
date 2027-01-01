import 'dart:math' as math;

import 'package:core_theme/core_theme.dart';
import 'package:core_ui/core_ui.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/design/tokens.dart';
import '../../../core/motion/motion.dart';
import '../../gallery/screens/gallery_screen.dart';
import '../../widgets/models/catalog.dart';
import '../../widgets/models/widget_content.dart';
import '../../widgets/models/widget_style.dart';
import '../../widgets/providers/widget_providers.dart';
import '../../widgets/widgets/format_pickers.dart';
import '../../widgets/widgets/native_preview.dart';
import '../widgets/access_controls.dart';
import '../widgets/content_controls.dart';
import '../widgets/controls.dart';
import '../widgets/primary_action.dart';
import '../widgets/tap_controls.dart';

/// Editing a design before adding it to the home screen.
class DraftEditorScreen extends StatelessWidget {
  const DraftEditorScreen({super.key, required this.design});
  final String design;

  @override
  Widget build(BuildContext context) => _Editor(
    target: DraftTarget(design),
    fixedSize: null,
    heroTag: designHeroTag(design),
  );
}

/// Editing a widget already on the home screen, or choosing the design for
/// one the launcher is placing ([configureDesign] set).
class PlacedEditorScreen extends ConsumerWidget {
  const PlacedEditorScreen({
    super.key,
    required this.widgetId,
    this.configureDesign,
  });
  final int widgetId;
  final String? configureDesign;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final placed = ref.watch(placedWidgetProvider(widgetId));
    final widget = placed.valueOrNull;
    if (widget == null) {
      return Scaffold(
        body: SafeArea(
          child: Column(
            children: [
              const _TopBar(title: '', caption: ''),
              Expanded(
                child: Center(
                  child: placed.isLoading
                      ? const CircularProgressIndicator()
                      : const _Gone(),
                ),
              ),
            ],
          ),
        ),
      );
    }
    final catalog = ref.watch(catalogProvider);
    final configuring = configureDesign != null;
    final design = catalog.design(configureDesign ?? widget.design);
    return _Editor(
      key: ValueKey(design.id),
      target: PlacedTarget(design.id, widgetId, configuring: configuring),
      fixedSize: design.size(widget.size),
      heroTag: configuring ? designHeroTag(design.id) : placedHeroTag(widgetId),
    );
  }
}

class _Gone extends StatelessWidget {
  const _Gone();

  @override
  Widget build(BuildContext context) => AppEmptyState(
    icon: Icons.widgets_outlined,
    title: 'This widget is gone',
    message: 'It is no longer on your home screen.',
    action: VaultButton(
      label: 'Back to designs',
      variant: VaultButtonVariant.secondary,
      isFullWidth: false,
      onPressed: () => context.go('/'),
    ),
  );
}

class _Editor extends ConsumerStatefulWidget {
  const _Editor({
    super.key,
    required this.target,
    required this.fixedSize,
    required this.heroTag,
  });

  final EditTarget target;
  final SizeInfo? fixedSize;
  final String heroTag;

  @override
  ConsumerState<_Editor> createState() => _EditorState();
}

class _EditorState extends ConsumerState<_Editor>
    with SingleTickerProviderStateMixin {
  late SizeInfo _size =
      widget.fixedSize ??
      ref.read(catalogProvider).design(widget.target.design).sizes.first;

  /// Control sections rise in one after another behind the stage hero.
  late final _enter = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1000),
  );

  @override
  void initState() {
    super.initState();
    _enter.forward();
  }

  @override
  void dispose() {
    _enter.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final catalog = ref.watch(catalogProvider);
    final design = catalog.design(widget.target.design);
    final style = ref.watch(styleProvider(widget.target));
    // Watched here so the choice outlives its section scrolling out of view.
    final tap = ref.watch(tapProvider(widget.target));
    final content = ContentKind.of(design.category) == null
        ? null
        : ref.watch(contentProvider(widget.target)).valueOrNull;
    final theme = Theme.of(context);
    final c = SuiteColors.of(context);
    final wide = MediaQuery.sizeOf(context).width >= 840;
    final typing = MediaQuery.viewInsetsOf(context).bottom > 0;
    final preview = Hero(
      tag: widget.heroTag,
      child: Backdrop(
        child: ConstrainedBox(
          constraints: BoxConstraints(maxHeight: wide ? 420 : 264),
          child: LayoutBuilder(
            builder: (context, box) {
              final aspect = _size.widthDp / _size.heightDp;
              // Centred with room around it, however small the stage gets.
              final width = math.min(
                (box.maxHeight - math.min(56, box.maxHeight / 4)) * aspect,
                box.maxWidth - 48,
              );
              return Center(
                child: SpringResponse(
                  trigger: style,
                  child: NativePreview(
                    design: design.id,
                    style: style,
                    content: content,
                    size: _size,
                    width: width,
                  ),
                ),
              );
            },
          ),
        ),
      ),
    );
    final stage = Padding(
      padding: const EdgeInsets.fromLTRB(Gap.l, 0, Gap.l, Gap.m),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          // Gives way when the keyboard leaves less room than it asks for.
          Flexible(child: preview),
          if (widget.fixedSize == null && design.sizes.length > 1)
            Padding(
              padding: const EdgeInsets.only(top: Gap.m),
              child: SizedBox(
                width: 64.0 * design.sizes.length + 6,
                child: PillSelector(
                  options: {for (final s in design.sizes) s: s.label},
                  selected: _size,
                  onSelected: (s) => setState(() => _size = s),
                ),
              ),
            ),
        ],
      ),
    );
    final options = [
      for (final t in design.toggles)
        // The theme sits beside the accent where there is one to pick.
        if (t.key != ToggleInfo.theme || !design.offers(StyleControl.accent)) t,
    ];
    final sections = <Widget>[
      if (design.motion != null)
        Padding(
          padding: const EdgeInsets.only(top: Gap.xl),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Padding(
                padding: const EdgeInsets.only(top: 6, right: Gap.s),
                child: Container(
                  width: 6,
                  height: 6,
                  decoration: BoxDecoration(
                    color: c.accent,
                    shape: BoxShape.circle,
                  ),
                ),
              ),
              Expanded(
                child: Text(design.motion!, style: theme.textTheme.bodySmall),
              ),
            ],
          ),
        ),
      if (design.access case final access?) AccessControls(access: access),
      if (content != null) ...contentControls(design.asks, widget.target),
      if (!design.takesEveryTap)
        TapControls(
          target: widget.target,
          pages: catalog.categories
              .firstWhere((c) => c.id == design.category)
              .pages,
          tap: tap,
        ),
      if (design.isThemed && design.offers(StyleControl.accent))
        _ThemeControls(target: widget.target, design: design),
      if (options.isNotEmpty)
        _ToggleControls(target: widget.target, toggles: options),
      if (design.formats.isNotEmpty)
        _FormatControls(target: widget.target, design: design),
      if (const {
        StyleControl.font,
        StyleControl.weight,
        StyleControl.size,
        StyleControl.spacing,
      }.any(design.offers))
        _TypeControls(target: widget.target, design: design),
      if (design.isThemed) ...[
        Section(
          title: 'Tile',
          child: _TileShape(target: widget.target, design: design),
        ),
      ] else ...[
        _ColourControls(target: widget.target, design: design),
        _SurfaceControls(target: widget.target, design: design),
      ],
      Padding(
        padding: const EdgeInsets.only(top: Gap.l),
        child: Column(
          children: [
            if (widget.target case PlacedTarget(
              :final widgetId,
              configuring: false,
            ))
              QuietButton(
                label: 'Change design',
                onTap: () => context.go('/widget/$widgetId/designs'),
              ),
            QuietButton(
              label: 'Reset to design defaults',
              onTap: () =>
                  ref.read(styleProvider(widget.target).notifier).reset(),
            ),
          ],
        ),
      ),
    ];
    final controls = ListView(
      physics: const BouncingScrollPhysics(
        parent: AlwaysScrollableScrollPhysics(),
      ),
      padding: const EdgeInsets.fromLTRB(Gap.xl, 0, Gap.xl, Gap.xl),
      children: [
        for (var i = 0; i < sections.length; i++)
          Entrance(animation: _enter, index: i, child: sections[i]),
      ],
    );
    // Below the controls, never over them, so a focused field can always be
    // scrolled into view. It steps aside while the keyboard is up.
    final action = Visibility(
      visible: !typing,
      maintainState: true,
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(Gap.xl, Gap.m, Gap.xl, Gap.l),
          child: PrimaryAction(target: widget.target, size: _size),
        ),
      ),
    );
    // The controls scroll away under a rule, set off from the stage above.
    final panel = Column(
      children: [
        Divider(height: 1, thickness: 1, color: c.hairline),
        Expanded(child: controls),
        action,
      ],
    );
    final bar = _TopBar(
      title: design.name,
      caption: catalog.categories
          .firstWhere((c) => c.id == design.category)
          .label
          .toUpperCase(),
    );
    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: wide
            ? Row(
                children: [
                  Expanded(
                    child: Column(
                      children: [
                        bar,
                        Flexible(child: stage),
                      ],
                    ),
                  ),
                  Expanded(child: panel),
                ],
              )
            : LayoutBuilder(
                builder: (context, body) => Column(
                  children: [
                    bar,
                    // The stage takes its own height up to half the screen,
                    // so the controls keep room when the keyboard is up.
                    ConstrainedBox(
                      constraints: BoxConstraints(
                        maxHeight: body.maxHeight / 2,
                      ),
                      child: stage,
                    ),
                    Expanded(child: panel),
                  ],
                ),
              ),
      ),
    );
  }
}

class _TopBar extends StatelessWidget {
  const _TopBar({required this.title, required this.caption});
  final String title;
  final String caption;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final c = SuiteColors.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(Gap.s, Gap.s, Gap.xl, Gap.m),
      child: Row(
        children: [
          Pressable(
            scale: 0.9,
            semanticLabel: 'Back',
            onTap: () => context.pop(),
            child: Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                border: Border.all(color: c.border),
              ),
              child: Icon(Icons.arrow_back, size: 20, color: c.textPrimary),
            ),
          ),
          const SizedBox(width: Gap.m),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: theme.textTheme.titleLarge),
                if (caption.isNotEmpty)
                  Text(caption, style: theme.textTheme.labelSmall),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ToggleControls extends ConsumerWidget {
  const _ToggleControls({required this.target, required this.toggles});
  final EditTarget target;
  final List<ToggleInfo> toggles;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final style = ref.watch(styleProvider(target));
    final notifier = ref.read(styleProvider(target).notifier);
    return Section(
      title: 'Options',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          for (final t in toggles)
            switch (t) {
              SwitchToggle(:final access) => Column(
                children: [
                  SwitchRow(
                    label: t.label,
                    note: t.note,
                    value: style.toggles[t.key] as bool? ?? t.defaultValue,
                    onChanged: (v) {
                      notifier.update((s) => s.withToggle(t.key, v));
                      if (v && access != null) {
                        askForAccess(context, ref, access);
                      }
                    },
                  ),
                  if (access != null &&
                      (style.toggles[t.key] as bool? ?? t.defaultValue))
                    AccessControls(access: access, titled: false),
                ],
              ),
              ChoiceToggle() => Padding(
                padding: const EdgeInsets.symmetric(vertical: Gap.s),
                child: _Choice(target: target, toggle: t),
              ),
            },
        ],
      ),
    );
  }
}

/// A choice under its label.
class _Choice extends ConsumerWidget {
  const _Choice({required this.target, required this.toggle});
  final EditTarget target;
  final ChoiceToggle toggle;

  @override
  Widget build(BuildContext context, WidgetRef ref) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Text(toggle.label, style: Theme.of(context).textTheme.bodyMedium),
      const SizedBox(height: Gap.s),
      OptionPicker(
        options: toggle.options,
        selected:
            ref.watch(styleProvider(target)).toggles[toggle.key] as String? ??
            toggle.defaultValue,
        onSelected: (v) => ref
            .read(styleProvider(target).notifier)
            .update((s) => s.withToggle(toggle.key, v)),
      ),
    ],
  );
}

/// A widget's own wording of the formats its design shows.
class _FormatControls extends ConsumerWidget {
  const _FormatControls({required this.target, required this.design});
  final EditTarget target;
  final DesignInfo design;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final style = ref.watch(styleProvider(target));
    final app = ref.watch(formatsProvider);
    return Section(
      title: 'Formats',
      child: FormatPickers(
        formats: [
          for (final f in ref.watch(catalogProvider).formats)
            if (design.formats.contains(f.key))
              ChoiceToggle(f.key, f.label, {
                ChoiceToggle.sameAsApp:
                    'Same as app (${f.options[app[f.key]]})',
                ...f.options,
              }, ChoiceToggle.sameAsApp),
        ],
        selected: (f) => style.toggles[f.key] as String? ?? f.defaultValue,
        onSelected: (f, v) => ref
            .read(styleProvider(target).notifier)
            .update((s) => s.withToggle(f.key, v)),
      ),
    );
  }
}

class _TypeControls extends ConsumerWidget {
  const _TypeControls({required this.target, required this.design});
  final EditTarget target;
  final DesignInfo design;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final style = ref.watch(styleProvider(target));
    final notifier = ref.read(styleProvider(target).notifier);
    final catalog = ref.watch(catalogProvider);
    final family = catalog.font(style.font);
    return Section(
      title: 'Typography',
      child: Column(
        children: [
          if (design.offers(StyleControl.font)) ...[
            SizedBox(
              height: 84,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                physics: const BouncingScrollPhysics(),
                clipBehavior: Clip.none,
                itemCount: catalog.fonts.length,
                separatorBuilder: (_, _) => const SizedBox(width: Gap.s),
                itemBuilder: (context, i) {
                  final f = catalog.fonts[i];
                  return _FontCard(
                    font: f,
                    weight: snapWeight(style.weight, f.weights),
                    selected: f.key == style.font,
                    onTap: () => notifier.update(
                      (s) => s.copyWith(
                        font: f.key,
                        weight: snapWeight(s.weight, f.weights),
                      ),
                    ),
                  );
                },
              ),
            ),
            const SizedBox(height: Gap.m),
          ],
          if (design.offers(StyleControl.weight))
            WeightSlider(
              font: family,
              weight: style.weight,
              onChanged: (w) => notifier.update((s) => s.copyWith(weight: w)),
            ),
          if (design.offers(StyleControl.size))
            LabeledSlider(
              label: 'Size',
              value: style.scale,
              min: WidgetStyle.minScale,
              max: WidgetStyle.maxScale,
              steps: 10,
              display: '${(style.scale * 100).round()}%',
              onChanged: (v) => notifier.update((s) => s.copyWith(scale: v)),
            ),
          if (design.offers(StyleControl.spacing))
            LabeledSlider(
              label: 'Spacing',
              value: style.tracking,
              min: WidgetStyle.minTracking,
              max: WidgetStyle.maxTracking,
              steps: 10,
              display: style.tracking.toStringAsFixed(2),
              onChanged: (v) => notifier.update((s) => s.copyWith(tracking: v)),
            ),
        ],
      ),
    );
  }
}

/// One family, drawn by the engine in its own face at the current weight.
class _FontCard extends StatelessWidget {
  const _FontCard({
    required this.font,
    required this.weight,
    required this.selected,
    required this.onTap,
  });

  final FontInfo font;
  final int weight;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final c = SuiteColors.of(context);
    return Pressable(
      semanticLabel: font.label,
      onTap: onTap,
      child: AnimatedContainer(
        duration: Motion.of(context, Motion.base),
        curve: Motion.ease,
        padding: const EdgeInsets.fromLTRB(Gap.m, Gap.s, Gap.l, Gap.s),
        decoration: BoxDecoration(
          color: c.surface,
          borderRadius: BorderRadius.circular(Radii.s),
          border: Border.all(
            color: selected ? c.accent : c.border,
            width: selected ? 2 : 1,
          ),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            _Specimen(font: font.key, weight: weight, color: c.textPrimary),
            const SizedBox(height: Gap.xs),
            Text(
              font.label.toUpperCase(),
              style: Theme.of(context).textTheme.labelSmall!.copyWith(
                color: selected ? c.textPrimary : c.textSecondary,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _Specimen extends ConsumerWidget {
  const _Specimen({
    required this.font,
    required this.weight,
    required this.color,
  });
  final String font;
  final int weight;
  final Color color;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final png = ref.watch(
      specimenProvider(SpecimenRequest(font, weight, color.toARGB32())),
    );
    final bytes = png.valueOrNull;
    return SizedBox(
      height: 32,
      child: AnimatedSwitcher(
        duration: Motion.of(context, Motion.base),
        layoutBuilder: (current, previous) => Stack(
          alignment: Alignment.centerLeft,
          children: [...previous, ?current],
        ),
        child: bytes == null
            ? const SizedBox(width: 72, key: ValueKey('empty'))
            : Image.memory(
                bytes,
                key: ValueKey('$font/$weight/${color.toARGB32()}'),
                height: 32,
              ),
      ),
    );
  }
}

class _ColourControls extends ConsumerWidget {
  const _ColourControls({required this.target, required this.design});
  final EditTarget target;
  final DesignInfo design;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final style = ref.watch(styleProvider(target));
    final notifier = ref.read(styleProvider(target).notifier);
    return Column(
      children: [
        if (design.offers(StyleControl.text))
          Section(
            title: 'Text',
            child: SwatchRow(
              colors: swatches,
              selected: style.text,
              onSelected: (c) => notifier.update((s) => s.copyWith(text: c)),
            ),
          ),
        if (design.offers(StyleControl.accent))
          Section(
            title: 'Accent',
            child: SwatchRow(
              colors: swatches,
              selected: style.accent,
              onSelected: (c) => notifier.update((s) => s.copyWith(accent: c)),
            ),
          ),
      ],
    );
  }
}

/// The one accent and the theme of an Instrument widget. The rest of its
/// palette belongs to the theme, so there is no text or surface colour to pick.
class _ThemeControls extends ConsumerWidget {
  const _ThemeControls({required this.target, required this.design});
  final EditTarget target;
  final DesignInfo design;

  @override
  Widget build(BuildContext context, WidgetRef ref) => Section(
    title: 'Accent',
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        AccentRow(
          selected: ref.watch(styleProvider(target)).accent,
          onSelected: (c) => ref
              .read(styleProvider(target).notifier)
              .update((s) => s.copyWith(accent: c)),
        ),
        for (final t in design.toggles)
          if (t is ChoiceToggle && t.key == ToggleInfo.theme)
            Padding(
              padding: const EdgeInsets.only(top: Gap.l),
              child: _Choice(target: target, toggle: t),
            ),
      ],
    ),
  );
}

/// How solid and how round the tile is, and how far its content keeps from
/// the edge where the theme does not settle that.
class _TileShape extends ConsumerWidget {
  const _TileShape({required this.target, required this.design});
  final EditTarget target;
  final DesignInfo design;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final style = ref.watch(styleProvider(target));
    final notifier = ref.read(styleProvider(target).notifier);
    return Column(
      children: [
        if (design.offers(StyleControl.opacity))
          LabeledSlider(
            label: 'Opacity',
            value: style.opacity,
            min: 0,
            max: 1,
            steps: 10,
            display: '${(style.opacity * 100).round()}%',
            onChanged: (v) => notifier.update((s) => s.copyWith(opacity: v)),
          ),
        if (design.offers(StyleControl.corners))
          LabeledSlider(
            label: 'Corners',
            value: style.radius,
            min: WidgetStyle.minRadius,
            max: WidgetStyle.maxRadius,
            steps: 12,
            display: '${style.radius.round()}',
            onChanged: (v) => notifier.update((s) => s.copyWith(radius: v)),
          ),
        if (!design.isThemed && design.offers(StyleControl.padding))
          LabeledSlider(
            label: 'Padding',
            value: style.padding,
            min: WidgetStyle.minPadding,
            max: WidgetStyle.maxPadding,
            steps: 10,
            display: '${style.padding.round()}',
            onChanged: (v) => notifier.update((s) => s.copyWith(padding: v)),
          ),
      ],
    );
  }
}

class _SurfaceControls extends ConsumerWidget {
  const _SurfaceControls({required this.target, required this.design});
  final EditTarget target;
  final DesignInfo design;

  /// A photo surface starts with a pick; cancelling keeps the current one.
  Future<void> _pickPhoto(BuildContext context, WidgetRef ref) async {
    final messenger = ScaffoldMessenger.of(context);
    final String? path;
    try {
      path = await ref.read(engineProvider).pickBackground();
    } on PlatformException catch (e) {
      messenger.showSnackBar(
        SnackBar(content: Text('Could not use that photo: ${e.message}')),
      );
      return;
    }
    if (path == null) return;
    ref
        .read(styleProvider(target).notifier)
        .update(
          (s) => s.copyWith(
            background: s.background.copyWith(kind: BgKind.photo, photo: path),
          ),
        );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final style = ref.watch(styleProvider(target));
    final notifier = ref.read(styleProvider(target).notifier);
    final bg = style.background;
    final theme = Theme.of(context);
    return Section(
      title: 'Surface',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (design.offers(StyleControl.surface)) ...[
            OptionPicker(
              options: {for (final k in BgKind.values) k: k.label},
              selected: bg.kind,
              onSelected: (k) => k == BgKind.photo && bg.photo == null
                  ? _pickPhoto(context, ref)
                  : notifier.update(
                      (s) => s.copyWith(background: bg.copyWith(kind: k)),
                    ),
            ),
            AnimatedSize(
              duration: Motion.of(context, Motion.base),
              curve: Motion.ease,
              alignment: Alignment.topCenter,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  if (bg.kind == BgKind.photo)
                    Padding(
                      padding: const EdgeInsets.only(top: Gap.s),
                      child: QuietButton(
                        label: 'Choose another photo',
                        onTap: () => _pickPhoto(context, ref),
                      ),
                    ),
                  if (bg.kind != BgKind.transparent &&
                      bg.kind != BgKind.photo) ...[
                    const SizedBox(height: Gap.l),
                    SwatchRow(
                      colors: swatches,
                      selected: bg.color,
                      onSelected: (c) => notifier.update(
                        (s) => s.copyWith(background: bg.copyWith(color: c)),
                      ),
                    ),
                  ],
                  if (bg.kind == BgKind.gradient) ...[
                    const SizedBox(height: Gap.m),
                    Text('Blends into', style: theme.textTheme.bodySmall),
                    const SizedBox(height: Gap.s),
                    SwatchRow(
                      colors: swatches,
                      selected: bg.color2,
                      onSelected: (c) => notifier.update(
                        (s) => s.copyWith(background: bg.copyWith(color2: c)),
                      ),
                    ),
                  ],
                ],
              ),
            ),
            const SizedBox(height: Gap.s),
          ],
          _TileShape(target: target, design: design),
        ],
      ),
    );
  }
}
