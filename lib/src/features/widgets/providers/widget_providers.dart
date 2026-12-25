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
    final store = ref.read(storeProvider);
    for (final d in ref.read(catalogProvider).designs.where((d) => d.isLight)) {
      final draft = store.draft(d.id);
      if (draft?.accent == previous) {
        await store.saveDraft(d.id, draft!.copyWith(accent: color));
      }
    }
    state = color;
    await ref.read(engineProvider).setLight(color);
    ref.invalidate(placedProvider);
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
        ? design.defaults.copyWith(accent: ref.read(lightProvider))
        : design.defaults;
  }
}

final contentProvider = NotifierProvider<ContentNotifier, WidgetContent>(
  ContentNotifier.new,
);

class ContentNotifier extends Notifier<WidgetContent> {
  Timer? _push;

  @override
  WidgetContent build() {
    ref.onDispose(() => _push?.cancel());
    return ref.read(storeProvider).content();
  }

  void update(WidgetContent Function(WidgetContent) change) {
    state = change(state);
    ref.read(storeProvider).saveContent(state);
    _push?.cancel();
    _push = Timer(
      const Duration(milliseconds: 350),
      () => ref.read(engineProvider).setContent(state),
    );
  }
}

/// Re-reads the user's content from disk. The launcher's configure screen runs
/// a second Flutter engine over the same preferences file with its own
/// in-memory copy, so this engine reloads whenever it returns to the front,
/// before it can write a stale copy back.
Future<void> reloadContent(ProviderContainer container) async {
  await container.read(sharedPreferencesProvider).reload();
  await container.read(storeProvider).reload();
  container.invalidate(contentProvider);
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
  const PreviewRequest(this.design, this.style, this.size);
  final String design;
  final WidgetStyle style;
  final SizeInfo size;

  @override
  bool operator ==(Object other) =>
      other is PreviewRequest &&
      other.design == design &&
      other.style == style &&
      other.size.id == size.id;

  @override
  int get hashCode => Object.hash(design, style, size.id);
}

/// A PNG of the exact RemoteViews the launcher would draw.
final previewProvider = FutureProvider.autoDispose
    .family<Uint8List, PreviewRequest>((ref, request) {
      ref.watch(minuteProvider);
      ref.watch(dataRevisionProvider);
      return ref
          .read(engineProvider)
          .render(request.design, request.style, request.size);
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
