import 'dart:convert';

import 'package:flutter/services.dart';

import '../models/catalog.dart';
import '../models/photo_album.dart';
import '../models/tap_choice.dart';
import '../models/widget_content.dart';
import '../models/widget_style.dart';

/// An app with a launcher icon.
class InstalledApp {
  const InstalledApp(this.component, this.label);

  /// The component name of its launcher activity.
  final String component;
  final String label;
}

/// Where the app was opened from.
sealed class LaunchTarget {
  const LaunchTarget(this.widgetId);
  final int widgetId;

  static LaunchTarget? fromMap(Map<Object?, Object?>? map) =>
      switch (map?['mode']) {
        'edit' => LaunchEdit(map!['id']! as int),
        'configure' => LaunchConfigure(map!['id']! as int),
        _ => null,
      };
}

/// A placed widget was tapped.
class LaunchEdit extends LaunchTarget {
  const LaunchEdit(super.widgetId);
}

/// The launcher is placing or reconfiguring a widget.
class LaunchConfigure extends LaunchTarget {
  const LaunchConfigure(super.widgetId);
}

/// Whether the user has allowed something a widget needs (engine/Access.kt).
enum AccessState {
  granted,

  /// The system permission dialog will show when requested.
  ask,

  /// Only a system settings page can grant it.
  blocked,
}

/// How asking the phone where it is ended (EngineChannel.locate).
enum LocateStatus {
  found,

  /// Refused; the system will ask again.
  denied,

  /// Only the app's settings page can allow it.
  blocked,

  /// Location is switched off on the phone.
  off,

  noFix,
}

/// The place is set exactly when the status is [LocateStatus.found].
typedef Located = ({LocateStatus status, City? city});

/// The single bridge to the Kotlin widget engine (android/.../EngineChannel.kt).
class Engine {
  Engine({this.onDataChanged, this.onLaunchTarget}) {
    _channel.setMethodCallHandler((call) async {
      switch (call.method) {
        case 'dataChanged':
          onDataChanged?.call();
        case 'launchTarget':
          final target = LaunchTarget.fromMap(
            call.arguments as Map<Object?, Object?>?,
          );
          if (target != null) onLaunchTarget?.call(target);
      }
    });
  }

  static const _channel = MethodChannel('tessera/engine');

  void Function()? onDataChanged;
  void Function(LaunchTarget)? onLaunchTarget;

  Future<Catalog> catalog() async => Catalog.fromJson(
    jsonDecode((await _channel.invokeMethod<String>('catalog'))!)
        as Map<String, dynamic>,
  );

  /// The design drawn by the same RemoteViews the launcher receives, with
  /// [content], else that of placed widget [widgetId], else the user's latest.
  Future<Uint8List> render(
    String design,
    WidgetStyle style,
    SizeInfo size, {
    WidgetContent? content,
    int? widgetId,
  }) async => (await _channel.invokeMethod<Uint8List>('render', {
    'content': _encode(content),
    'id': widgetId,
    'design': design,
    'style': jsonEncode(style.toJson()),
    'widthDp': size.widthDp,
    'heightDp': size.heightDp,
  }))!;

  Future<Uint8List> specimen(
    String font,
    int weight,
    String text,
    double size,
    Color color,
  ) async => (await _channel.invokeMethod<Uint8List>('specimen', {
    'font': font,
    'weight': weight,
    'text': text,
    'size': size,
    'color': color.toARGB32(),
  }))!;

  Future<List<PlacedWidget>> placed() async => [
    for (final p
        in jsonDecode((await _channel.invokeMethod<String>('placed'))!)
            as List<dynamic>)
      PlacedWidget.fromJson(p as Map<String, dynamic>),
  ];

  /// Rebinds placed widget [id]; false when it has left the home screen.
  Future<bool> bind(int id, String design, WidgetStyle style) async =>
      (await _channel.invokeMethod<bool>('bind', {
        'id': id,
        'design': design,
        'style': jsonEncode(style.toJson()),
      }))!;

  /// Changes what a tap on placed widget [id] opens; false when it has left
  /// the home screen.
  Future<bool> setTap(int id, TapChoice? tap) async => (await _channel
      .invokeMethod<bool>('setTap', {'id': id, 'tap': _encodeTap(tap)}))!;

  static String? _encodeTap(TapChoice? tap) =>
      tap == null ? null : jsonEncode(tap.toJson());

  /// The installed apps a tap may open, by name.
  Future<List<InstalledApp>> apps() async => [
    for (final a
        in jsonDecode((await _channel.invokeMethod<String>('apps'))!)
            as List<dynamic>)
      InstalledApp(
        (a as Map<String, dynamic>)['component'] as String,
        a['label'] as String,
      ),
  ];

  /// The app's icon as a PNG, or null once it has been uninstalled.
  Future<Uint8List?> appIcon(String component) =>
      _channel.invokeMethod<Uint8List>('appIcon', {'component': component});

  /// The bytes of a file the user picks, or null when the pick was cancelled.
  Future<Uint8List?> pickText() => _channel.invokeMethod<Uint8List>('pickText');

  Future<bool> canPin() async => (await _channel.invokeMethod<bool>('canPin'))!;

  Future<bool> pin(
    String design,
    WidgetStyle style,
    SizeInfo size,
    WidgetContent? content,
    TapChoice? tap,
  ) async => (await _channel.invokeMethod<bool>('pin', {
    'content': _encode(content),
    'tap': _encodeTap(tap),
    'design': design,
    'style': jsonEncode(style.toJson()),
    'size': size.id,
  }))!;

  /// Brings the home screen to the front, unless the user has already left
  /// the app.
  Future<void> showHome() => _channel.invokeMethod('showHome');

  Future<void> finishConfigure(
    String design,
    WidgetStyle style,
    WidgetContent? content,
    TapChoice? tap,
  ) => _channel.invokeMethod('finishConfigure', {
    'content': _encode(content),
    'tap': _encodeTap(tap),
    'design': design,
    'style': jsonEncode(style.toJson()),
  });

  /// What placed widget [widgetId] shows or, without one, what is filled in
  /// for the next widget of the kind [design] is.
  Future<WidgetContent> content(String design, {int? widgetId}) async =>
      WidgetContent.fromJson(
        jsonDecode(
              (await _channel.invokeMethod<String>('content', {
                'design': design,
                'id': widgetId,
              }))!,
            )
            as Map<String, dynamic>,
      );

  Future<void> setContent(
    String design,
    WidgetContent content, {
    int? widgetId,
  }) => _channel.invokeMethod('setContent', {
    'design': design,
    'id': widgetId,
    'content': _encode(content),
  });

  static String? _encode(WidgetContent? content) =>
      content == null ? null : jsonEncode(content.toJson());

  /// Hands over content the app kept for all widgets together.
  Future<void> settleContent(Map<String, dynamic> content) =>
      _channel.invokeMethod('settleContent', {'json': jsonEncode(content)});

  /// Opens the system photo picker for up to [max] photos and imports the
  /// picks; none when the picker was cancelled.
  Future<List<AlbumPhoto>> pickPhotos(int max) async => [
    for (final p
        in jsonDecode(
              (await _channel.invokeMethod<String>('pickPhotos', {
                'max': max,
              }))!,
            )
            as List<dynamic>)
      AlbumPhoto.fromJson(p as Map<String, dynamic>),
  ];

  /// Picks one image for a photo surface; its id, or null when the picker
  /// was cancelled.
  Future<String?> pickBackground() =>
      _channel.invokeMethod<String>('pickBackground');

  /// A photo's decrypted JPEG.
  Future<Uint8List> photoBytes(String id) async =>
      (await _channel.invokeMethod<Uint8List>('photoBytes', {'id': id}))!;

  /// Where the app's encrypted documents live and the key that seals them.
  /// The engine owns the key because widgets decrypt without Flutter.
  Future<({String dir, Uint8List key})> vault() async {
    final vault = (await _channel.invokeMapMethod<String, Object>('vault'))!;
    return (dir: vault['dir']! as String, key: vault['key']! as Uint8List);
  }

  /// Fetches the forecast for [city] now.
  Future<void> refreshWeather(City city) => _channel.invokeMethod(
    'refreshWeather',
    {'city': jsonEncode(city.toJson())},
  );

  Future<AccessState> access(String id) async => AccessState.values.byName(
    (await _channel.invokeMethod<String>('access', {'id': id}))!,
  );

  /// Shows the system dialog; resolves to the access after the user answers.
  Future<AccessState> requestAccess(String id) async =>
      AccessState.values.byName(
        (await _channel.invokeMethod<String>('requestAccess', {'id': id}))!,
      );

  Future<void> openAccessSettings(String id) =>
      _channel.invokeMethod('openAccessSettings', {'id': id});

  /// Makes [color] the Instrument accent, on every placed widget that wore
  /// the last one.
  Future<void> setAccent(Color color) =>
      _channel.invokeMethod('setAccent', {'color': color.toARGB32()});

  /// Makes [value] the app's value of format [key], which every widget without
  /// a choice of its own follows.
  Future<void> setFormat(String key, String value) =>
      _channel.invokeMethod('setFormat', {'key': key, 'value': value});

  /// The app's place, or null until the user sets one.
  Future<City?> place() async {
    final json = await _channel.invokeMethod<String>('place');
    return json == null ? null : _city(json);
  }

  /// Makes [city] the app's place: fetches its forecast and redraws every
  /// widget without a place of its own.
  Future<void> setPlace(City city) =>
      _channel.invokeMethod('setPlace', {'city': jsonEncode(city.toJson())});

  /// Asks where the phone is, asking first for permission if need be; a place
  /// found is called [name].
  Future<Located> locate(String name) async {
    final answer = (await _channel.invokeMapMethod<String, String>('locate', {
      'name': name,
    }))!;
    final city = answer['city'];
    return (
      status: LocateStatus.values.byName(answer['status']!),
      city: city == null ? null : _city(city),
    );
  }

  static City _city(String json) =>
      City.fromJson(jsonDecode(json) as Map<String, dynamic>);

  Future<void> openLocationSettings() =>
      _channel.invokeMethod('openLocationSettings');

  Future<void> openAppSettings() => _channel.invokeMethod('openAppSettings');

  Future<LaunchTarget?> launchTarget() async => LaunchTarget.fromMap(
    await _channel.invokeMethod<Map<Object?, Object?>>('launchTarget'),
  );
}
