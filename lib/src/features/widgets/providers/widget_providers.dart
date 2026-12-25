import 'dart:async';
import 'dart:typed_data';

import 'package:flutter/painting.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../data/tessera_store.dart';
import '../models/catalog.dart';
import '../models/widget_content.dart';
import '../models/widget_style.dart';
import '../services/engine.dart';
import '../services/weather_service.dart';

/// Overridden in main() with the instance loaded before runApp.
final sharedPreferencesProvider = Provider<SharedPreferences>(
  (ref) => throw StateError('sharedPreferencesProvider not overridden'),
);

/// Overridden in main() so the channel handlers exist before the first frame.
final engineProvider = Provider<Engine>(
  (ref) => throw StateError('engineProvider not overridden'),
);

/// Overridden in main() with the catalog read before runApp.
final catalogProvider = Provider<Catalog>(
  (ref) => throw StateError('catalogProvider not overridden'),
);

/// Overridden in main() with the store opened before runApp.
final storeProvider = Provider<TesseraStore>(
  (ref) => throw StateError('storeProvider not overridden'),
);
final weatherServiceProvider = Provider((ref) => WeatherService());

/// Bumped whenever native live data (battery, weather) changes, so previews
/// redraw with it.
final dataRevisionProvider = StateProvider<int>((ref) => 0);

/// Ticks on each minute boundary so previews show the time the home-screen
/// TextClocks show.
final minuteProvider = StreamProvider<DateTime>((ref) async* {
  while (true) {
    final now = DateTime.now();
    yield now;
    await Future<void>.delayed(
      Duration(seconds: 60 - now.second, milliseconds: -now.millisecond),
    );
  }
});

/// What an editor is editing: a design's draft, or a placed widget.
sealed class EditTarget {
  const EditTarget(this.design);
  final String design;
}

class DraftTarget extends EditTarget {
  const DraftTarget(super.design);
  @override
  bool operator ==(Object other) =>
      other is DraftTarget && other.design == design;
  @override
  int get hashCode => design.hashCode;
}

class PlacedTarget extends EditTarget {
  const PlacedTarget(super.design, this.widgetId, {required this.configuring});
  final int widgetId;

  /// True when the launcher opened Tessera to configure this widget.
  final bool configuring;

  @override
  bool operator ==(Object other) =>
      other is PlacedTarget &&
      other.design == design &&
      other.widgetId == widgetId &&
      other.configuring == configuring;
  @override
  int get hashCode => Object.hash(design, widgetId, configuring);
}

/// The One Light colour. Choosing one recolours every widget and draft that
/// wore the previous one; those given their own colour keep it.
final lightProvider = NotifierProvider<LightNotifier, Color>(LightNotifier.new);

class LightNotifier extends Notifier<Color> {
  @override
  Color build() => ref.read(catalogProvider).light;

  Future<void> choose(Color color) async {
    final previous = state;
    if (color == previous) return;
    await _restyleDrafts(
      ref,
      (s) => s.accent == previous,
      (s) => s.copyWith(accent: color),
    );
    state = color;
    await ref.read(engineProvider).setLight(color);
    ref.invalidate(placedProvider);
  }
}

/// The One Light glow, chosen for all widgets under the same rule.
final glowProvider = NotifierProvider<GlowNotifier, double>(GlowNotifier.new);

class GlowNotifier extends Notifier<double> {
  @override
  double build() => ref.read(catalogProvider).glow;

  Future<void> choose(double glow) async {
    final previous = state;
    if (glow == previous) return;
    await _restyleDrafts(
      ref,
      (s) => s.glow == previous,
      (s) => s.copyWith(glow: glow),
    );
    state = glow;
    await ref.read(engineProvider).setGlow(glow);
    ref.invalidate(placedProvider);
  }
}

Future<void> _restyleDrafts(
  Ref ref,
  bool Function(WidgetStyle) wears,
  WidgetStyle Function(WidgetStyle) change,
) async {
  final store = ref.read(storeProvider);
  for (final d in ref.read(catalogProvider).designs.where((d) => d.isLight)) {
    final draft = store.draft(d.id);
    if (draft != null && wears(draft)) {
      await store.saveDraft(d.id, change(draft));
    }
  }
}

/// Disposed with the screens editing it, so a placed widget's editor always
/// opens on that widget's current binding.
final styleProvider = NotifierProvider.autoDispose
    .family<StyleNotifier, WidgetStyle, EditTarget>(StyleNotifier.new);

class StyleNotifier extends AutoDisposeFamilyNotifier<WidgetStyle, EditTarget> {
  Timer? _push;

  @override
  WidgetStyle build(EditTarget target) {
    final engine = ref.read(engineProvider);
    ref.onDispose(() {
      // Leaving the editor right after an edit still applies it.
      final push = _push;
      if (push != null && push.isActive) {
        push.cancel();
        final placed = target as PlacedTarget;
        engine.bind(placed.widgetId, placed.design, _pending!);
      }
    });
    // The placed editor is built only once its widget has loaded.
    PlacedWidget placed(int id) =>
        ref.read(placedWidgetProvider(id)).requireValue!;
    WidgetStyle draft() =>
        ref.read(storeProvider).draft(target.design) ?? _defaults(target);
    switch (target) {
      case DraftTarget():
        ref.watch(lightProvider);
        ref.watch(glowProvider);
        return draft();
      case PlacedTarget(:final widgetId, configuring: true):
        // Reconfiguring a widget that already shows this design keeps its look.
        final widget = placed(widgetId);
        return widget.bound && widget.design == target.design
            ? widget.style
            : draft();
      case PlacedTarget(:final widgetId):
        // The widget can be restyled behind an open editor, as by Turn off in
        // the live notification. An edit still on its way there is newer.
        ref.listen(placedWidgetProvider(widgetId), (_, next) {
          if (next.isLoading || _pending != null) return;
          final style = next.valueOrNull?.style;
          if (style != null) state = style;
        });
        return placed(widgetId).style;
    }
  }

  /// The style waiting in [_push] or being bound; null once the widget has it.
  WidgetStyle? _pending;

  void update(WidgetStyle Function(WidgetStyle) change) {
    state = change(state);
    switch (arg) {
      case DraftTarget(:final design):
        ref.read(storeProvider).saveDraft(design, state);
      case PlacedTarget(:final widgetId, :final design, configuring: false):
        // Sliders emit many values per second; the widget only needs the
        // one the user settles on.
        _push?.cancel();
        _pending = state;
        _push = Timer(const Duration(milliseconds: 350), () async {
          final sent = _pending!;
          final kept = await ref
              .read(engineProvider)
              .bind(widgetId, design, sent);
          if (identical(_pending, sent)) _pending = null;
          ref.invalidate(placedProvider);
          // Removed while its editor was open: the editor shows that.
          if (!kept) ref.invalidate(placedWidgetProvider(widgetId));
        });
      case PlacedTarget(configuring: true):
        break;
    }
  }

  void reset() => update((_) => _defaults(arg));

  /// The design as shipped, in the user's light if it is a One Light one.
  WidgetStyle _defaults(EditTarget target) {
    final design = ref.read(catalogProvider).design(target.design);
    return design.isLight
        ? design.defaults.copyWith(
            accent: ref.read(lightProvider),
            glow: ref.read(glowProvider),
          )
        : design.defaults;
  }
}

/// What the widget being edited shows, read from the engine, which keeps it
/// with the widget.
final contentProvider = AsyncNotifierProvider.autoDispose
    .family<ContentNotifier, WidgetContent, EditTarget>(ContentNotifier.new);

class ContentNotifier
    extends AutoDisposeFamilyAsyncNotifier<WidgetContent, EditTarget> {
  Timer? _push;

  /// Edited and not yet stored. While the launcher places a widget it stays
  /// so until the user confirms, as the style does.
  WidgetContent? _unsaved;

  static int? _widgetId(EditTarget target) => switch (target) {
    PlacedTarget(:final widgetId) => widgetId,
    DraftTarget() => null,
  };

  @override
  Future<WidgetContent> build(EditTarget target) {
    final engine = ref.read(engineProvider);
    ref.onDispose(() {
      // Leaving the editor right after an edit still applies it.
      if (_push?.isActive ?? false) {
        _push!.cancel();
        engine.setContent(
          target.design,
          _unsaved!,
          widgetId: _widgetId(target),
        );
      }
    });
    // The launcher's configure screen, a second engine, can change it too.
    ref.listen(dataRevisionProvider, (_, _) => _follow());
    return engine.content(target.design, widgetId: _widgetId(target));
  }

  Future<void> _follow() async {
    if (_unsaved != null || state.isLoading) return;
    final before = state;
    final stored = await ref
        .read(engineProvider)
        .content(arg.design, widgetId: _widgetId(arg));
    if (identical(state, before)) state = AsyncData(stored);
  }

  void edit(WidgetContent Function(WidgetContent) change) {
    final edited = change(state.requireValue);
    state = AsyncData(edited);
    _unsaved = edited;
    if (arg case PlacedTarget(configuring: true)) return;
    _push?.cancel();
    _push = Timer(const Duration(milliseconds: 350), () async {
      await ref
          .read(engineProvider)
          .setContent(arg.design, edited, widgetId: _widgetId(arg));
      if (identical(_unsaved, edited)) _unsaved = null;
    });
  }
}

final accessProvider = FutureProvider.autoDispose.family<AccessState, String>(
  (ref, id) => ref.read(engineProvider).access(id),
);

/// An album photo's JPEG, decrypted by the engine.
final photoBytesProvider = FutureProvider.autoDispose.family<Uint8List, String>(
  (ref, id) => ref.read(engineProvider).photoBytes(id),
);

final placedProvider = FutureProvider<List<PlacedWidget>>((ref) {
  ref.watch(dataRevisionProvider);
  return ref.read(engineProvider).placed();
});

/// One placed widget as the engine has it now, or null once it has left
/// the home screen. Disposed with its editor, so every editor opens on the
/// widget's current binding rather than an earlier read of [placedProvider].
final placedWidgetProvider = FutureProvider.autoDispose
    .family<PlacedWidget?, int>((ref, id) async {
      ref.watch(dataRevisionProvider);
      final placed = await ref.read(engineProvider).placed();
      return placed.where((p) => p.id == id).firstOrNull;
    });

class PreviewRequest {
  const PreviewRequest(
    this.design,
    this.style,
    this.size, {
    this.content,
    this.widgetId,
  });
  final String design;
  final WidgetStyle style;
  final SizeInfo size;

  /// What an open editor holds; an edit always makes a new object.
  final WidgetContent? content;
  final int? widgetId;

  @override
  bool operator ==(Object other) =>
      other is PreviewRequest &&
      other.design == design &&
      other.style == style &&
      other.size.id == size.id &&
      identical(other.content, content) &&
      other.widgetId == widgetId;

  @override
  int get hashCode => Object.hash(design, style, size.id, content, widgetId);
}

/// A PNG of the exact RemoteViews the launcher would draw.
final previewProvider = FutureProvider.autoDispose
    .family<Uint8List, PreviewRequest>((ref, request) {
      ref.watch(minuteProvider);
      ref.watch(dataRevisionProvider);
      return ref
          .read(engineProvider)
          .render(
            request.design,
            request.style,
            request.size,
            content: request.content,
            widgetId: request.widgetId,
          );
    });

class SpecimenRequest {
  const SpecimenRequest(this.font, this.weight, this.argb);
  final String font;
  final int weight;
  final int argb;

  @override
  bool operator ==(Object other) =>
      other is SpecimenRequest &&
      other.font == font &&
      other.weight == weight &&
      other.argb == argb;

  @override
  int get hashCode => Object.hash(font, weight, argb);
}

final specimenProvider = FutureProvider.family<Uint8List, SpecimenRequest>(
  (ref, r) => ref
      .read(engineProvider)
      .specimen(r.font, r.weight, 'Aa 12:45', 22, Color(r.argb)),
);
