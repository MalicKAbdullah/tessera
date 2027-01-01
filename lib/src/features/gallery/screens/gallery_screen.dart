import 'dart:math' as math;

import 'package:core_star/core_star.dart';
import 'package:core_theme/core_theme.dart';
import 'package:core_ui/core_ui.dart';
import 'package:core_update/core_update.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/design/tokens.dart';
import '../../../core/motion/motion.dart';
import '../../editor/widgets/controls.dart';
import '../../intro/intro_overlay.dart';
import '../../settings/settings_providers.dart';
import '../../widgets/models/catalog.dart';
import '../../widgets/models/widget_style.dart';
import '../../widgets/providers/widget_providers.dart';
import '../../widgets/widgets/native_preview.dart';

/// Hero tag shared by a preview in the gallery and the editor stage it opens.
String designHeroTag(String design) => 'design-$design';
String placedHeroTag(int widgetId) => 'placed-$widgetId';

/// Every design, one collection at a time, by category, those that follow the
/// phone's theme in dark and light together. With [configuring]
/// set, the launcher is placing that widget and only designs that fit its
/// slot are offered; with [changing] set, the same for a widget already
/// placed, which takes the design tapped.
class GalleryScreen extends ConsumerStatefulWidget {
  const GalleryScreen({super.key, this.configuring, this.changing});
  final int? configuring;
  final int? changing;

  int? get slotOf => configuring ?? changing;

  @override
  ConsumerState<GalleryScreen> createState() => _GalleryScreenState();
}

class _GalleryScreenState extends ConsumerState<GalleryScreen>
    with TickerProviderStateMixin {
  /// Pull distance past the top that refreshes previews.
  static const _pullRefresh = 90.0;

  late String _collection = ref.read(catalogProvider).collections.first.id;
  late List<CategoryInfo> _categories;
  late TabController _tabs;

  /// Header and home-screen strip, once per visit.
  late final _enter = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 900),
  );

  /// Design cards; replays on every category change.
  late final _grid = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1100),
  );
  final _scroll = ScrollController();
  final _markKey = GlobalKey();
  late bool _intro;
  bool _pulled = false;

  @override
  void initState() {
    super.initState();
    _openCollection();
    _intro = widget.slotOf == null && !ref.read(storeProvider).introSeen;
    if (!_intro) _reveal();
    _scroll.addListener(_onScroll);
  }

  /// Tabs for the categories the collection has designs in.
  void _openCollection() {
    final catalog = ref.read(catalogProvider);
    _categories = [
      for (final c in catalog.categories)
        if (catalog.designs.any(
          (d) => d.collection == _collection && d.category == c.id,
        ))
          c,
    ];
    _tabs = TabController(length: _categories.length + 1, vsync: this)
      ..addListener(_onTab);
  }

  /// Keeps the open category where the other collection has it too.
  void _switchCollection(String collection) {
    final category = _category;
    final old = _tabs;
    setState(() {
      _collection = collection;
      _openCollection();
      _tabs.index = 1 + _categories.indexWhere((c) => c.id == category);
    });
    WidgetsBinding.instance.addPostFrameCallback((_) => old.dispose());
    _grid.forward(from: 0);
  }

  Future<void> _take(int widgetId, DesignInfo design) async {
    await ref
        .read(engineProvider)
        .bind(
          widgetId,
          design.id,
          ref.read(styleProvider(DraftTarget(design.id))),
        );
    ref
      ..invalidate(placedProvider)
      ..invalidate(placedWidgetProvider(widgetId));
    if (mounted) context.go('/widget/$widgetId');
  }

  void _reveal() {
    _enter.forward();
    _grid.forward();
  }

  @override
  void dispose() {
    _tabs.dispose();
    _enter.dispose();
    _grid.dispose();
    _scroll.dispose();
    super.dispose();
  }

  String? get _category =>
      _tabs.index == 0 ? null : _categories[_tabs.index - 1].id;

  void _onTab() {
    if (_tabs.indexIsChanging) return;
    setState(() {});
    _grid.forward(from: 0);
  }

  void _onScroll() {
    final pull = -_scroll.offset;
    if (!_pulled && pull > _pullRefresh) {
      _pulled = true;
      HapticFeedback.lightImpact();
      ref.read(dataRevisionProvider.notifier).state++;
    } else if (_pulled && pull < 8) {
      _pulled = false;
    }
  }

  void _introDone() {
    ref.read(storeProvider).markIntroSeen();
    setState(() => _intro = false);
  }

  @override
  Widget build(BuildContext context) {
    final catalog = ref.watch(catalogProvider);
    final loaded = ref.watch(placedProvider).valueOrNull;
    // Which designs fit is unknown until the widget being configured is read.
    if (widget.slotOf != null && loaded == null) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    final placed = loaded ?? const [];
    final slot = widget.slotOf == null
        ? null
        : placed.where((p) => p.id == widget.slotOf).firstOrNull;
    final category = slot?.category ?? _category;
    final designs = [
      for (final d in catalog.designs)
        if (d.collection == _collection &&
            (category == null || d.category == category) &&
            (slot == null || d.sizes.any((s) => s.id == slot.size)))
          d,
    ];
    final sections = <_Section>[
      for (final c in catalog.categories)
        if (designs.where((d) => d.category == c.id).toList() case final own
            when own.isNotEmpty)
          (category: c, designs: own),
    ];
    final configuring = widget.slotOf != null;
    final gallery = Scaffold(
      body: SafeArea(
        bottom: false,
        child: CustomScrollView(
          controller: _scroll,
          physics: const BouncingScrollPhysics(
            parent: AlwaysScrollableScrollPhysics(),
          ),
          slivers: [
            SliverToBoxAdapter(
              child: _Header(
                scroll: _scroll,
                enter: _enter,
                markKey: _markKey,
                markVisible: !_intro,
                showSettings: !configuring,
                showBack: widget.changing != null,
                title: configuring
                    ? 'Choose a design'
                    : 'Widgets,\nquietly yours.',
                subtitle: slot == null
                    ? '${designs.length} ${designs.length == 1 ? 'DESIGN' : 'DESIGNS'}'
                    : 'FOR YOUR ${slot.category.toUpperCase()} WIDGET',
              ),
            ),
            if (!configuring) ...[
              const SliverToBoxAdapter(child: _Update()),
              const SliverToBoxAdapter(child: _Star()),
              if (placed.isNotEmpty)
                SliverToBoxAdapter(
                  child: Entrance(
                    animation: _enter,
                    index: 1,
                    child: _PlacedStrip(placed: placed),
                  ),
                ),
            ],
            SliverToBoxAdapter(
              child: _Collections(
                collections: catalog.collections,
                selected: _collection,
                onSelected: _switchCollection,
              ),
            ),
            if (!configuring)
              SliverPersistentHeader(
                pinned: true,
                delegate: _TabsHeader(
                  tabs: _tabs,
                  labels: ['All', for (final c in _categories) c.label],
                  canvas: SuiteColors.of(context).background,
                ),
              ),
            if (designs.isEmpty)
              SliverFillRemaining(
                hasScrollBody: false,
                child: _Empty(configuring: configuring),
              )
            else
              _Designs(
                sections: sections,
                titled: category == null,
                scope: category ?? 'all',
                card: (d, i) => Entrance(
                  animation: _grid,
                  index: i,
                  child: _DesignCard(
                    design: d,
                    widgetId: widget.changing,
                    size: slot == null ? d.sizes.first : d.size(slot.size),
                    onTap: () => switch (widget) {
                      GalleryScreen(changing: final id?) => _take(id, d),
                      GalleryScreen(configuring: final id?) => context.go(
                        '/configure/$id/${d.id}',
                      ),
                      _ => context.go('/design/${d.id}'),
                    },
                  ),
                ),
              ),
          ],
        ),
      ),
    );
    // The gallery keeps its place in the tree when the overlay leaves, so
    // its scroll position and animations carry on.
    return Stack(
      children: [
        gallery,
        if (_intro)
          Positioned.fill(
            child: IntroOverlay(
              markTarget: _markKey,
              onReveal: _reveal,
              onDone: _introDone,
            ),
          ),
      ],
    );
  }
}

class _Header extends StatelessWidget {
  const _Header({
    required this.scroll,
    required this.enter,
    required this.markKey,
    required this.markVisible,
    required this.showSettings,
    required this.showBack,
    required this.title,
    required this.subtitle,
  });

  final ScrollController scroll;
  final Animation<double> enter;
  final GlobalKey markKey;
  final bool markVisible;
  final bool showSettings;
  final bool showBack;
  final String title;
  final String subtitle;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final reduced = Motion.reduced(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(Gap.xl, Gap.s, Gap.s, Gap.l),
      child: AnimatedBuilder(
        animation: scroll,
        builder: (context, _) {
          final offset = scroll.hasClients ? scroll.offset : 0.0;
          final pull = reduced ? 0.0 : (-offset / 140).clamp(0.0, 1.0);
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              SizedBox(
                height: AppSpacing.tapTarget,
                child: Row(
                  children: [
                    if (showBack)
                      IconButton(
                        tooltip: 'Back',
                        onPressed: () => context.pop(),
                        icon: const Icon(Icons.arrow_back),
                      ),
                    Opacity(
                      opacity: markVisible ? 1 : 0,
                      child: SuiteAppIcon(
                        key: markKey,
                        app: SuiteApp.tessera,
                        size: 28,
                      ),
                    ),
                    const SizedBox(width: Gap.m),
                    Text('Tessera', style: theme.textTheme.titleLarge),
                    const SizedBox(width: Gap.m),
                    // Wraps rather than overflowing at large text sizes.
                    Expanded(
                      child: Text(
                        subtitle,
                        textAlign: TextAlign.end,
                        style: theme.textTheme.labelSmall,
                      ),
                    ),
                    if (showSettings)
                      IconButton(
                        tooltip: 'Settings',
                        onPressed: () => context.go('/settings'),
                        icon: const Icon(Icons.settings_outlined),
                      ),
                  ],
                ),
              ),
              const SizedBox(height: Gap.xl),
              Entrance(
                animation: enter,
                index: 0,
                child: Transform.translate(
                  // Only the overscroll moves the title: any shift while
                  // scrolling would push it into the content below.
                  offset: Offset(0, pull * 18),
                  child: Opacity(
                    opacity: (1 - offset / 180).clamp(0.0, 1.0),
                    child: Text(title, style: theme.textTheme.displaySmall),
                  ),
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}

/// Which collection the gallery shows, and the accent Instrument widgets wear.
class _Collections extends ConsumerWidget {
  const _Collections({
    required this.collections,
    required this.selected,
    required this.onSelected,
  });

  final List<CollectionInfo> collections;
  final String selected;
  final ValueChanged<String> onSelected;

  @override
  Widget build(BuildContext context, WidgetRef ref) => Padding(
    padding: const EdgeInsets.fromLTRB(Gap.l, Gap.s, Gap.l, Gap.m),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        PillSelector(
          options: {for (final c in collections) c.id: c.label},
          selected: selected,
          onSelected: onSelected,
        ),
        AnimatedSize(
          duration: Motion.of(context, Motion.base),
          curve: Motion.ease,
          alignment: Alignment.topCenter,
          child: selected == DesignInfo.instrumentCollection
              ? Padding(
                  padding: const EdgeInsets.fromLTRB(Gap.xs, Gap.l, 0, 0),
                  child: AccentRow(
                    selected: ref.watch(accentProvider),
                    onSelected: ref.read(accentProvider.notifier).choose,
                  ),
                )
              : const SizedBox(width: double.infinity),
        ),
      ],
    ),
  );
}

/// Heads a category's designs where the gallery shows every one.
class _CategoryTitle extends StatelessWidget {
  const _CategoryTitle(this.label);
  final String label;

  @override
  Widget build(BuildContext context) => Semantics(
    header: true,
    child: Padding(
      padding: const EdgeInsets.fromLTRB(Gap.xl, Gap.m, Gap.xl, Gap.xs),
      child: Text(label, style: Theme.of(context).textTheme.titleLarge),
    ),
  );
}

/// Category tabs; the ink pill glides between them with the controller.
class _TabsHeader extends SliverPersistentHeaderDelegate {
  _TabsHeader({required this.tabs, required this.labels, required this.canvas});

  final TabController tabs;
  final List<String> labels;
  final Color canvas;

  static const _height = 60.0;

  @override
  double get minExtent => _height;
  @override
  double get maxExtent => _height;

  @override
  Widget build(BuildContext context, double shrink, bool overlaps) {
    final c = SuiteColors.of(context);
    final theme = Theme.of(context);
    return AnimatedContainer(
      duration: Motion.of(context, Motion.base),
      decoration: BoxDecoration(
        color: canvas,
        border: Border(
          bottom: BorderSide(
            color: overlaps ? c.hairline : c.hairline.withValues(alpha: 0),
          ),
        ),
      ),
      alignment: Alignment.centerLeft,
      child: TabBar(
        controller: tabs,
        isScrollable: true,
        tabAlignment: TabAlignment.start,
        padding: const EdgeInsets.symmetric(horizontal: Gap.l),
        labelPadding: const EdgeInsets.symmetric(horizontal: Gap.l),
        dividerColor: Colors.transparent,
        indicatorSize: TabBarIndicatorSize.tab,
        indicator: BoxDecoration(
          color: c.accentContainer,
          borderRadius: BorderRadius.circular(Radii.pill),
        ),
        indicatorPadding: const EdgeInsets.symmetric(vertical: 12),
        labelColor: c.textPrimary,
        unselectedLabelColor: c.textSecondary,
        labelStyle: theme.textTheme.labelLarge!.copyWith(fontSize: 14),
        unselectedLabelStyle: theme.textTheme.labelLarge!.copyWith(
          fontSize: 14,
        ),
        overlayColor: const WidgetStatePropertyAll(Colors.transparent),
        splashFactory: NoSplash.splashFactory,
        onTap: (_) => HapticFeedback.selectionClick(),
        tabs: [for (final l in labels) Tab(text: l, height: _height)],
      ),
    );
  }

  @override
  bool shouldRebuild(_TabsHeader old) =>
      old.tabs != tabs || old.labels != labels || old.canvas != canvas;
}

/// Widgets already on the home screen; tapping one edits it in place.
class _PlacedStrip extends ConsumerWidget {
  const _PlacedStrip({required this.placed});
  final List<PlacedWidget> placed;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final theme = Theme.of(context);
    final catalog = ref.watch(catalogProvider);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(Gap.xl, Gap.s, Gap.xl, Gap.m),
          child: Text('ON YOUR HOME SCREEN', style: theme.textTheme.labelSmall),
        ),
        SizedBox(
          height: 116,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            physics: const BouncingScrollPhysics(),
            padding: const EdgeInsets.symmetric(horizontal: Gap.page),
            itemCount: placed.length,
            separatorBuilder: (_, _) => const SizedBox(width: Gap.m),
            itemBuilder: (context, i) {
              final p = placed[i];
              final design = catalog.design(p.design);
              final shown =
                  design.sizes.where((s) => s.id == p.size).firstOrNull ??
                  design.sizes.first;
              return Pressable(
                semanticLabel: 'Edit ${design.name}',
                onTap: () => context.go('/widget/${p.id}'),
                child: Hero(
                  tag: placedHeroTag(p.id),
                  child: Backdrop(
                    radius: Radii.m,
                    child: Padding(
                      padding: const EdgeInsets.all(Gap.m),
                      child: NativePreview(
                        design: p.design,
                        style: p.style,
                        widgetId: p.id,
                        size: shown,
                        width: 92 * shown.widthDp / shown.heightDp,
                      ),
                    ),
                  ),
                ),
              );
            },
          ),
        ),
        const SizedBox(height: Gap.s),
      ],
    );
  }
}

typedef _Section = ({CategoryInfo category, List<DesignInfo> designs});

/// Every category's cards in one lazy list. A sliver builds at least one child
/// however far below the screen it is, so a sliver for each category would
/// have a picture drawn for each before the gallery's first frame.
class _Designs extends StatelessWidget {
  const _Designs({
    required this.sections,
    required this.titled,
    required this.scope,
    required this.card,
  });

  static const _maxCardWidth = 480.0;

  final List<_Section> sections;
  final bool titled;

  /// Tells one selection's rows from another's, so none keeps the pictures of
  /// the row it replaces.
  final String scope;

  /// The card of a design, given its place in its category.
  final Widget Function(DesignInfo design, int index) card;

  @override
  Widget build(BuildContext context) => SliverLayoutBuilder(
    builder: (context, constraints) {
      final width = constraints.crossAxisExtent - 2 * Gap.l;
      final columns = (width / (_maxCardWidth + Gap.m)).ceil();
      final side = (width - Gap.m * (columns - 1)) / columns;
      final rows = [
        for (final section in sections) ...[
          if (titled) _CategoryTitle(section.category.label),
          const SizedBox(height: Gap.s),
          for (var i = 0; i < section.designs.length; i += columns)
            Padding(
              key: ValueKey('$scope/${section.designs[i].id}'),
              padding: EdgeInsets.fromLTRB(
                Gap.l,
                0,
                Gap.l,
                i + columns < section.designs.length || section != sections.last
                    ? Gap.xl
                    : Gap.xxl * 2,
              ),
              child: Row(
                spacing: Gap.m,
                children: [
                  for (
                    var n = i;
                    n < math.min(i + columns, section.designs.length);
                    n++
                  )
                    SizedBox.square(
                      dimension: side,
                      child: card(section.designs[n], n),
                    ),
                ],
              ),
            ),
        ],
      ];
      return SliverList.builder(
        itemCount: rows.length,
        itemBuilder: (context, i) => rows[i],
      );
    },
  );
}

class _DesignCard extends ConsumerWidget {
  const _DesignCard({
    required this.design,
    required this.size,
    required this.onTap,
    required this.widgetId,
  });
  final DesignInfo design;

  /// The placed widget whose content it is previewed with, if it is for one.
  final int? widgetId;
  final SizeInfo size;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final theme = Theme.of(context);
    final c = SuiteColors.of(context);
    final style = ref.watch(styleProvider(DraftTarget(design.id)));
    return Pressable(
      semanticLabel: design.name,
      onTap: onTap,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: Hero(
              tag: designHeroTag(design.id),
              child: Backdrop(
                child: _Looks(
                  design: design.id,
                  styles: design.isThemed
                      ? [
                          for (final theme in const ['dark', 'light'])
                            style.withToggle(ToggleInfo.theme, theme),
                        ]
                      : [style],
                  widgetId: widgetId,
                  size: size,
                ),
              ),
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(Gap.xs, Gap.m, Gap.xs, 0),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.center,
              children: [
                Expanded(
                  child: Text(design.name, style: theme.textTheme.titleMedium),
                ),
                if (design.motion != null) ...[
                  Container(
                    width: 6,
                    height: 6,
                    decoration: BoxDecoration(
                      color: c.accent,
                      shape: BoxShape.circle,
                    ),
                  ),
                  const SizedBox(width: Gap.xs + 2),
                  Text('MOTION', style: theme.textTheme.labelSmall),
                  const SizedBox(width: Gap.m),
                ],
                Text(
                  design.sizes.map((s) => s.label).join(' '),
                  style: theme.textTheme.labelMedium,
                ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(Gap.xs, Gap.xs, Gap.xs, 0),
            child: Text(
              design.blurb,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: theme.textTheme.bodySmall,
            ),
          ),
        ],
      ),
    );
  }
}

/// One design in each of [styles], as large as the card allows: a wide widget
/// above the next, a square one beside it.
class _Looks extends StatelessWidget {
  const _Looks({
    required this.design,
    required this.styles,
    required this.widgetId,
    required this.size,
  });

  final String design;
  final List<WidgetStyle> styles;
  final int? widgetId;
  final SizeInfo size;

  static const _gap = Gap.m;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, box) {
      final aspect = size.widthDp / size.heightDp;
      final stacked = aspect > 1;
      final gaps = _gap * (styles.length - 1);
      final across = box.maxWidth - 48 - (stacked ? 0 : gaps);
      final down = box.maxHeight - 48 - (stacked ? gaps : 0);
      final width = math.min(
        across / (stacked ? 1 : styles.length),
        down / (stacked ? styles.length : 1) * aspect,
      );
      return Center(
        child: Flex(
          direction: stacked ? Axis.vertical : Axis.horizontal,
          mainAxisSize: MainAxisSize.min,
          spacing: _gap,
          children: [
            for (final style in styles)
              NativePreview(
                design: design,
                style: style,
                widgetId: widgetId,
                size: size,
                width: width,
                kept: true,
              ),
          ],
        ),
      );
    },
  );
}

class _Empty extends StatelessWidget {
  const _Empty({required this.configuring});
  final bool configuring;

  @override
  Widget build(BuildContext context) => AppEmptyState(
    icon: Icons.widgets_outlined,
    title: configuring ? 'Nothing fits this slot yet' : 'No designs here yet',
    message: configuring
        ? 'Try a different widget size from your launcher.'
        : 'New designs arrive with updates.',
  );
}

/// A newer release on GitHub, until dismissed for the session.
class _Update extends ConsumerWidget {
  const _Update();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final info = ref.watch(updateCheckProvider).valueOrNull;
    if (info == null || ref.watch(updateDismissedProvider)) {
      return const SizedBox.shrink();
    }
    return Padding(
      padding: const EdgeInsets.fromLTRB(Gap.l, 0, Gap.l, Gap.l),
      child: UpdateBanner(
        info: info,
        onUpdate: () => ref.read(updateServiceProvider).openDownload(info),
        onDismiss: () =>
            ref.read(updateDismissedProvider.notifier).state = true,
      ),
    );
  }
}

/// The request for a GitHub star; it takes no space until it is due.
class _Star extends ConsumerWidget {
  const _Star();

  @override
  Widget build(BuildContext context, WidgetRef ref) => Padding(
    padding: const EdgeInsets.symmetric(horizontal: Gap.l),
    child: StarCard(
      prompt: ref.watch(starPromptProvider),
      ready: ref.watch(starReadyProvider),
    ),
  );
}
