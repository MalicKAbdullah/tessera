import 'package:flutter/painting.dart';

import 'tap_choice.dart';
import 'widget_content.dart';
import 'widget_style.dart';

/// The design catalog, served by the native registry (engine/Registry.kt) so
/// a design added in Kotlin appears here with no Dart change.
class Catalog {
  const Catalog({
    required this.fonts,
    required this.collections,
    required this.accents,
    required this.accent,
    required this.categories,
    required this.designs,
    this.formats = const [],
    this.place,
  });

  final List<FontInfo> fonts;

  /// In gallery order; the first is where a new user starts.
  final List<CollectionInfo> collections;

  /// The named accents offered for the Instrument collection.
  final List<AccentInfo> accents;

  /// The user's accent when the catalog was read (see accentProvider).
  final Color accent;
  final List<CategoryInfo> categories;
  final List<DesignInfo> designs;

  /// The formats set once for the whole app, each with the app's value when the
  /// catalog was read as its default (see formatsProvider).
  final List<ChoiceToggle> formats;

  /// The app's place when the catalog was read (see appPlaceProvider).
  final City? place;

  DesignInfo design(String id) => designs.firstWhere((d) => d.id == id);
  FontInfo font(String key) => fonts.firstWhere((f) => f.key == key);
  List<DesignInfo> inCategory(String category) =>
      designs.where((d) => d.category == category).toList();

  factory Catalog.fromJson(Map<String, dynamic> json) => Catalog(
    fonts: [
      for (final f in json['fonts'] as List<dynamic>)
        FontInfo.fromJson(f as Map<String, dynamic>),
    ],
    collections: [
      for (final c in json['collections'] as List<dynamic>)
        CollectionInfo(
          (c as Map<String, dynamic>)['id'] as String,
          c['label'] as String,
        ),
    ],
    accents: [
      for (final l in json['accents'] as List<dynamic>)
        AccentInfo(
          (l as Map<String, dynamic>)['label'] as String,
          Color(l['color'] as int),
        ),
    ],
    accent: Color(json['accent'] as int),
    categories: [
      for (final c in json['categories'] as List<dynamic>)
        CategoryInfo(
          (c as Map<String, dynamic>)['id'] as String,
          c['label'] as String,
          pages: [
            for (final p in c['pages'] as List<dynamic>)
              PhonePageInfo(
                (p as Map<String, dynamic>)['id'] as String,
                p['label'] as String,
              ),
          ],
        ),
    ],
    designs: [
      for (final d in json['designs'] as List<dynamic>)
        DesignInfo.fromJson(d as Map<String, dynamic>),
    ],
    formats: [
      for (final f in json['formats'] as List<dynamic>)
        ToggleInfo.fromJson(f as Map<String, dynamic>) as ChoiceToggle,
    ],
    place: switch (json['place']) {
      final Map<String, dynamic> place => City.fromJson(place),
      _ => null,
    },
  );
}

class CollectionInfo {
  const CollectionInfo(this.id, this.label);
  final String id;
  final String label;
}

class AccentInfo {
  const AccentInfo(this.label, this.color);
  final String label;
  final Color color;
}

/// Something the user must allow before a design or option can work, with the
/// words that explain it (engine/Access.kt).
class AccessInfo {
  const AccessInfo({
    required this.id,
    required this.title,
    required this.on,
    required this.off,
    required this.blocked,
    required this.pitch,
    required this.points,
  });

  final String id;
  final String title;

  /// Shown while it is allowed; null when there is nothing to say then.
  final String? on;
  final String off;
  final String blocked;
  final String pitch;
  final List<String> points;

  static AccessInfo? fromJson(Map<String, dynamic>? json) => json == null
      ? null
      : AccessInfo(
          id: json['id'] as String,
          title: json['title'] as String,
          on: json['on'] as String?,
          off: json['off'] as String,
          blocked: json['blocked'] as String,
          pitch: json['pitch'] as String,
          points: (json['points'] as List<dynamic>).cast<String>(),
        );
}

class CategoryInfo {
  const CategoryInfo(this.id, this.label, {this.pages = const []});
  final String id;
  final String label;

  /// The pages of this phone a widget's tap may open.
  final List<PhonePageInfo> pages;
}

class PhonePageInfo {
  const PhonePageInfo(this.id, this.label);
  final String id;
  final String label;
}

class FontInfo {
  const FontInfo(this.key, this.label, this.weights);
  final String key;
  final String label;
  final List<int> weights;

  factory FontInfo.fromJson(Map<String, dynamic> json) => FontInfo(
    json['key'] as String,
    json['label'] as String,
    (json['weights'] as List<dynamic>).cast<int>(),
  );
}

class SizeInfo {
  const SizeInfo(this.id, this.cols, this.rows, this.widthDp, this.heightDp);
  final String id;
  final int cols;
  final int rows;
  final double widthDp;
  final double heightDp;

  String get label => '$cols×$rows';

  factory SizeInfo.fromJson(Map<String, dynamic> json) => SizeInfo(
    json['id'] as String,
    json['cols'] as int,
    json['rows'] as int,
    (json['widthDp'] as num).toDouble(),
    (json['heightDp'] as num).toDouble(),
  );
}

sealed class ToggleInfo {
  const ToggleInfo(this.key, this.label);
  final String key;
  final String label;

  /// The choice of tile every themed design has: 'system', 'dark' or 'light'.
  static const theme = 'theme';

  factory ToggleInfo.fromJson(Map<String, dynamic> json) => switch (json['type']
      as String) {
    'switch' => SwitchToggle(
      json['key'] as String,
      json['label'] as String,
      json['default'] as bool,
      note: json['note'] as String?,
      access: AccessInfo.fromJson(json['access'] as Map<String, dynamic>?),
    ),
    'choice' => ChoiceToggle(json['key'] as String, json['label'] as String, {
      for (final o in json['options'] as List<dynamic>)
        (o as Map<String, dynamic>)['value'] as String: o['label'] as String,
    }, json['default'] as String),
    final t => throw FormatException('Unknown toggle type $t'),
  };
}

class SwitchToggle extends ToggleInfo {
  const SwitchToggle(
    super.key,
    super.label,
    this.defaultValue, {
    this.note,
    this.access,
  });
  final bool defaultValue;

  /// What switching it on costs.
  final String? note;

  /// Asked for when the user switches it on.
  final AccessInfo? access;
}

class ChoiceToggle extends ToggleInfo {
  const ChoiceToggle(super.key, super.label, this.options, this.defaultValue);

  /// A widget's value of a format while it words it as the rest of the app.
  static const sameAsApp = 'app';

  /// value -> label, in display order.
  final Map<String, String> options;
  final String defaultValue;
}

/// A part of a style the editor lets the user choose (engine/Model.kt).
enum StyleControl {
  font,
  weight,
  size,
  spacing,
  text,
  accent,
  surface,
  opacity,
  corners,
  padding,
}

class DesignInfo {
  const DesignInfo({
    required this.id,
    required this.category,
    required this.collection,
    required this.name,
    required this.blurb,
    required this.motion,
    required this.sizes,
    required this.defaults,
    required this.toggles,
    this.asks = const [],
    this.access,
    this.takesEveryTap = false,
    this.formats = const {},
    this.settled = const {},
  });

  /// The collection whose surface and text colour belong to the theme, with
  /// one accent for all of its widgets (engine/Model.kt).
  static const instrumentCollection = 'instrument';

  final String id;
  final String category;
  final String collection;
  final String name;
  final String blurb;
  final String? motion;
  final List<SizeInfo> sizes;
  final WidgetStyle defaults;
  final List<ToggleInfo> toggles;

  /// What the design shows of the user's own, in the editor's order.
  final List<ContentField> asks;
  final AccessInfo? access;

  /// Whether the design's own tap zones cover all of it, which leaves no tap
  /// for the user to choose.
  final bool takesEveryTap;

  /// The keys of the formats the design shows (see [Catalog.formats]).
  final Set<String> formats;

  /// What the design decides itself, so the editor does not offer it.
  final Set<StyleControl> settled;

  bool offers(StyleControl control) => !settled.contains(control);

  bool get isThemed => collection == instrumentCollection;

  SizeInfo size(String id) => sizes.firstWhere((s) => s.id == id);

  factory DesignInfo.fromJson(Map<String, dynamic> json) => DesignInfo(
    id: json['id'] as String,
    category: json['category'] as String,
    collection: json['collection'] as String,
    access: AccessInfo.fromJson(json['access'] as Map<String, dynamic>?),
    asks: [
      for (final f in json['asks'] as List<dynamic>)
        ContentField.values.byName(f as String),
    ],
    name: json['name'] as String,
    blurb: json['blurb'] as String,
    motion: json['motion'] as String?,
    takesEveryTap: json['takesEveryTap'] as bool,
    formats: {...(json['formats'] as List<dynamic>).cast<String>()},
    settled: {
      for (final c in json['settled'] as List<dynamic>)
        StyleControl.values.byName(c as String),
    },
    sizes: [
      for (final s in json['sizes'] as List<dynamic>)
        SizeInfo.fromJson(s as Map<String, dynamic>),
    ],
    defaults: WidgetStyle.fromJson(json['defaults'] as Map<String, dynamic>),
    toggles: [
      for (final t in json['toggles'] as List<dynamic>)
        ToggleInfo.fromJson(t as Map<String, dynamic>),
    ],
  );
}

/// A widget on the home screen and what it is bound to.
class PlacedWidget {
  const PlacedWidget({
    required this.id,
    required this.category,
    required this.size,
    required this.bound,
    required this.design,
    required this.style,
    this.tap,
  });

  final int id;
  final String category;
  final String size;

  /// False while it shows its slot's default because the user has not
  /// chosen a design for it.
  final bool bound;
  final String design;
  final WidgetStyle style;
  final TapChoice? tap;

  factory PlacedWidget.fromJson(Map<String, dynamic> json) => PlacedWidget(
    id: json['id'] as int,
    category: json['category'] as String,
    size: json['size'] as String,
    bound: json['bound'] as bool,
    design: json['design'] as String,
    style: WidgetStyle.fromJson(json['style'] as Map<String, dynamic>),
    tap: TapChoice.fromJson(json['tap'] as Map<String, dynamic>?),
  );
}
