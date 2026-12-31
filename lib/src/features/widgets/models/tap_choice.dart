/// What the user chose a tap on a placed widget to open (engine/TapTarget.kt).
/// A widget without a choice opens its editor.
sealed class TapChoice {
  const TapChoice();

  Map<String, Object> toJson();

  static TapChoice? fromJson(Map<String, dynamic>? json) => switch (json) {
    null => null,
    {'page': final String id} => PageTap(id),
    _ => AppTap(json['app'] as String),
  };
}

/// One of the phone's pages offered for the widget's category.
class PageTap extends TapChoice {
  const PageTap(this.id);
  final String id;

  @override
  Map<String, Object> toJson() => {'page': id};

  @override
  bool operator ==(Object other) => other is PageTap && other.id == id;
  @override
  int get hashCode => id.hashCode;
}

/// An installed app, by the component name of its launcher activity.
class AppTap extends TapChoice {
  const AppTap(this.component);
  final String component;

  @override
  Map<String, Object> toJson() => {'app': component};

  @override
  bool operator ==(Object other) =>
      other is AppTap && other.component == component;
  @override
  int get hashCode => component.hashCode;
}
