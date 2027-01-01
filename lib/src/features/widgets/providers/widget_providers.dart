import 'dart:async';
import 'dart:typed_data';

import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../data/tessera_store.dart';
import '../models/catalog.dart';
import '../models/tap_choice.dart';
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
/// widgets show. Silent until the first boundary: a tick on subscribing would
/// have every preview drawn twice.
final minuteProvider = StreamProvider<DateTime>((ref) async* {
  while (true) {
    final now = DateTime.now();
    await Future<void>.delayed(
      Duration(seconds: 60 - now.second, milliseconds: -now.millisecond),
    );
    yield DateTime.now();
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

/// The accent of the Instrument collection. Choosing one recolours every
/// widget and draft that wore the previous one; those given their own keep it.
final accentProvider = NotifierProvider<AccentNotifier, Color>(
  AccentNotifier.new,
);

class AccentNotifier extends Notifier<Color> {
  @override
  Color build() => ref.read(catalogProvider).accent;

  Future<void> choose(Color color) async {
    final previous = state;
    if (color == previous) return;
    final store = ref.read(storeProvider);
    // Every draft changes before the first await: an accent chosen while they
    // are being written has to find them all wearing this one.
    final writes = [
      for (final d in ref.read(catalogProvider).designs)
        if (store.draft(d.id) case final draft?
            when d.isThemed && draft.accent == previous)
          store.saveDraft(d.id, draft.copyWith(accent: color)),
    ];
    state = color;
    await Future.wait(writes);
    await ref.read(engineProvider).setAccent(color);
    ref.invalidate(placedProvider);
  }
}

/// What of a placed widget's edits has not reached it yet.
enum Edit { style, content, tap }

/// The edits still on their way to the widget, each there from the moment it
/// is made until the engine has drawn the widget with it.
final applyingProvider = NotifierProvider.autoDispose
    .family<ApplyingNotifier, Set<Edit>, EditTarget>(ApplyingNotifier.new);

class ApplyingNotifier
    extends AutoDisposeFamilyNotifier<Set<Edit>, EditTarget> {
  @override
  Set<Edit> build(EditTarget target) => const {};

  void began(Edit edit) => state = {...state, edit};
  void arrived(Edit edit) => state = state.difference({edit});
}

/// The app's value of each format, by key. The engine redraws the widgets that
/// follow it, which bumps [dataRevisionProvider] for the previews.
final formatsProvider = NotifierProvider<FormatsNotifier, Map<String, String>>(
  FormatsNotifier.new,
);

class FormatsNotifier extends Notifier<Map<String, String>> {
  @override
  Map<String, String> build() => {
    for (final f in ref.read(catalogProvider).formats) f.key: f.defaultValue,
  };

  Future<void> choose(String key, String value) async {
    state = {...state, key: value};
    await ref.read(engineProvider).setFormat(key, value);
  }
}

/// The app's place. Read again with the live data, as the engine moves it with
/// a phone it follows, and a widget's editor can set the first one.
final appPlaceProvider = NotifierProvider<AppPlaceNotifier, City?>(
  AppPlaceNotifier.new,
);

class AppPlaceNotifier extends Notifier<City?> {
  /// A name being typed, not yet sent: the engine redraws for each place it
  /// is given. Held here so that leaving the screen does not lose it.
  Timer? _naming;

  @override
  City? build() {
    ref.listen(dataRevisionProvider, (_, _) => _follow());
    // It may have moved since the catalog was read.
    scheduleMicrotask(_follow);
    return ref.read(catalogProvider).place;
  }

  Future<void> _follow() async {
    final before = state;
    final stored = await ref.read(engineProvider).place();
    final typing = _naming?.isActive ?? false;
    if (identical(state, before) && !typing) state = stored;
  }

  void rename(City city) {
    state = city;
    _naming?.cancel();
    _naming = Timer(
      const Duration(milliseconds: 600),
      () => ref.read(engineProvider).setPlace(city),
    );
  }

  Future<void> choose(City city) async {
    _naming?.cancel();
    state = city;
    await ref.read(engineProvider).setPlace(city);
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
    // Kept for as long as the editor is open, whoever shows it.
    ref.listen(applyingProvider(target), (_, _) {});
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
        ref.watch(accentProvider);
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
        final applying = ref.read(applyingProvider(arg).notifier)
          ..began(Edit.style);
        _push = Timer(const Duration(milliseconds: 350), () async {
          final sent = _pending!;
          final kept = await ref
              .read(engineProvider)
              .bind(widgetId, design, sent);
          if (identical(_pending, sent)) {
            _pending = null;
            applying.arrived(Edit.style);
          }
          ref.invalidate(placedProvider);
          // Removed while its editor was open: the editor shows that.
          if (!kept) ref.invalidate(placedWidgetProvider(widgetId));
        });
      case PlacedTarget(configuring: true):
        break;
    }
  }

  void reset() => update((_) => _defaults(arg));

  /// The design as shipped, in the user's accent if its collection has one.
  WidgetStyle _defaults(EditTarget target) {
    final design = ref.read(catalogProvider).design(target.design);
    return design.isThemed
        ? design.defaults.copyWith(accent: ref.read(accentProvider))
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
    // Kept for as long as the editor is open, whoever shows it.
    ref.listen(applyingProvider(target), (_, _) {});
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
    final applying = ref.read(applyingProvider(arg).notifier)
      ..began(Edit.content);
    _push?.cancel();
    _push = Timer(const Duration(milliseconds: 350), () async {
      await ref
          .read(engineProvider)
          .setContent(arg.design, edited, widgetId: _widgetId(arg));
      if (identical(_unsaved, edited)) {
        _unsaved = null;
        applying.arrived(Edit.content);
      }
    });
  }
}

/// What a tap on the widget being edited opens; null opens its editor.
final tapProvider = NotifierProvider.autoDispose
    .family<TapNotifier, TapChoice?, EditTarget>(TapNotifier.new);

class TapNotifier extends AutoDisposeFamilyNotifier<TapChoice?, EditTarget> {
  @override
  TapChoice? build(EditTarget target) => switch (target) {
    DraftTarget() => ref.read(storeProvider).draftTap(target.design),
    // The placed editor is built only once its widget has loaded.
    PlacedTarget(:final widgetId) =>
      ref.read(placedWidgetProvider(widgetId)).requireValue!.tap,
  };

  Future<void> choose(TapChoice? tap) async {
    state = tap;
    switch (arg) {
      case DraftTarget(:final design):
        await ref.read(storeProvider).saveDraftTap(design, tap);
      case PlacedTarget(:final widgetId, configuring: false):
        final applying = ref.read(applyingProvider(arg).notifier)
          ..began(Edit.tap);
        final kept = await ref.read(engineProvider).setTap(widgetId, tap);
        if (identical(state, tap)) applying.arrived(Edit.tap);
        ref.invalidate(placedProvider);
        // Removed while its editor was open: the editor shows that.
        if (!kept) ref.invalidate(placedWidgetProvider(widgetId));
      case PlacedTarget(configuring: true):
        break;
    }
  }
}

/// Listed again on every return to Tessera: apps come and go while it is away.
final appsProvider = FutureProvider.autoDispose<List<InstalledApp>>((ref) {
  final lifecycle = AppLifecycleListener(onResume: ref.invalidateSelf);
  ref.onDispose(lifecycle.dispose);
  return ref.read(engineProvider).apps();
});

final appIconProvider = FutureProvider.autoDispose.family<Uint8List?, String>(
  (ref, component) => ref.read(engineProvider).appIcon(component),
);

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
    this.kept = false,
  });
  final String design;
  final WidgetStyle style;
  final SizeInfo size;

  /// What an open editor holds; an edit always makes a new object.
  final WidgetContent? content;
  final int? widgetId;

  /// Whether the picture outlives being on screen, for lists that scroll it
  /// away and back. Not part of which picture it is.
  final bool kept;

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
      if (request.kept) ref.keepAlive();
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
