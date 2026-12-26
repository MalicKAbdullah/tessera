import 'photo_album.dart';

/// One thing the editor asks the user for (data/ContentStore.kt).
enum ContentField {
  city('Choose a city first'),
  note('Write something first'),
  checklist('Add an item first'),
  date('Pick a date first'),
  events('Add an event first'),
  photos('Add a photo first');

  const ContentField(this.missing);

  /// What the editor's main button says until the widget has [isIn].
  final String missing;

  bool isIn(WidgetContent content) => switch (this) {
    city => content.city != null,
    note => content.note.trim().isNotEmpty,
    checklist => content.checklist.isNotEmpty,
    date => content.countdownDate != null,
    events => content.events.isNotEmpty,
    photos => content.album.photos.isNotEmpty,
  };
}

/// What a category's widgets ask the user for; each widget keeps its own
/// (android/.../data/ContentStore.kt).
enum ContentKind {
  city,
  note,
  countdown,
  photos;

  /// Null for a category that shows nothing of the user's own.
  static ContentKind? of(String category) => switch (category) {
    'weather' || 'sky' => city,
    'note' => note,
    'countdown' => countdown,
    'photo' => photos,
    _ => null,
  };
}

/// What the user gave one widget.
class WidgetContent {
  const WidgetContent({
    required this.album,
    this.note = '',
    this.noteAuthor = '',
    this.countdownTitle = '',
    this.countdownDate,
    this.countdownStart,
    this.events = const [],
    this.checklist = const [],
    this.city,
  });

  final PhotoAlbum album;
  final String note;
  final String noteAuthor;
  final String countdownTitle;
  final DateTime? countdownDate;

  /// The day [countdownDate] was chosen: where a progress ring starts.
  final DateTime? countdownStart;

  /// Further events for the multi-countdown list.
  final List<CountdownEvent> events;
  final List<ChecklistItem> checklist;
  final City? city;

  WidgetContent copyWith({
    PhotoAlbum? album,
    String? note,
    String? noteAuthor,
    String? countdownTitle,
    DateTime? countdownDate,
    DateTime? countdownStart,
    List<CountdownEvent>? events,
    List<ChecklistItem>? checklist,
    City? city,
  }) => WidgetContent(
    album: album ?? this.album,
    note: note ?? this.note,
    noteAuthor: noteAuthor ?? this.noteAuthor,
    countdownTitle: countdownTitle ?? this.countdownTitle,
    countdownDate: countdownDate ?? this.countdownDate,
    countdownStart: countdownStart ?? this.countdownStart,
    events: events ?? this.events,
    checklist: checklist ?? this.checklist,
    city: city ?? this.city,
  );

  /// Picks the target and restarts the progress ring from [today].
  WidgetContent withCountdownDate(DateTime picked, DateTime today) => copyWith(
    countdownDate: picked,
    countdownStart: DateTime(today.year, today.month, today.day),
  );

  Map<String, Object?> toJson() => {
    'album': album.toJson(),
    'note': note,
    'noteAuthor': noteAuthor,
    'countdownTitle': countdownTitle,
    'countdownDate': countdownDate?.toIso8601String(),
    'countdownStart': countdownStart?.toIso8601String(),
    'events': [for (final e in events) e.toJson()],
    'checklist': [for (final i in checklist) i.toJson()],
    'city': city?.toJson(),
  };

  factory WidgetContent.fromJson(Map<String, dynamic> json) => WidgetContent(
    album: PhotoAlbum.fromJson(json['album'] as Map<String, dynamic>),
    note: json['note'] as String,
    noteAuthor: json['noteAuthor'] as String,
    countdownTitle: json['countdownTitle'] as String,
    countdownDate: switch (json['countdownDate']) {
      final String s => DateTime.parse(s),
      _ => null,
    },
    // Content saved before these fields existed has none of them.
    countdownStart: switch (json['countdownStart']) {
      final String s => DateTime.parse(s),
      _ => null,
    },
    events: [
      for (final e in (json['events'] as List<dynamic>? ?? const []))
        CountdownEvent.fromJson(e as Map<String, dynamic>),
    ],
    checklist: [
      for (final i in (json['checklist'] as List<dynamic>? ?? const []))
        ChecklistItem.fromJson(i as Map<String, dynamic>),
    ],
    city: switch (json['city']) {
      final Map<String, dynamic> m => City.fromJson(m),
      _ => null,
    },
  );
}

class CountdownEvent {
  const CountdownEvent({required this.title, required this.date});
  final String title;
  final DateTime date;

  Map<String, Object> toJson() => {
    'title': title,
    'date': date.toIso8601String(),
  };

  factory CountdownEvent.fromJson(Map<String, dynamic> json) => CountdownEvent(
    title: json['title'] as String,
    date: DateTime.parse(json['date'] as String),
  );
}

class ChecklistItem {
  const ChecklistItem({required this.text, this.done = false});
  final String text;
  final bool done;

  ChecklistItem toggled() => ChecklistItem(text: text, done: !done);

  Map<String, Object> toJson() => {'text': text, 'done': done};

  factory ChecklistItem.fromJson(Map<String, dynamic> json) =>
      ChecklistItem(text: json['text'] as String, done: json['done'] as bool);
}

class City {
  const City({
    required this.name,
    required this.region,
    required this.latitude,
    required this.longitude,
    required this.zone,
  });

  final String name;
  final String region;
  final double latitude;
  final double longitude;

  /// The city's time zone, such as Europe/Lisbon. Null in content saved before
  /// cities carried one, and where the city search knows none.
  final String? zone;

  Map<String, Object?> toJson() => {
    'name': name,
    'region': region,
    'latitude': latitude,
    'longitude': longitude,
    'zone': zone,
  };

  factory City.fromJson(Map<String, dynamic> json) => City(
    name: json['name'] as String,
    region: json['region'] as String,
    latitude: (json['latitude'] as num).toDouble(),
    longitude: (json['longitude'] as num).toDouble(),
    zone: json['zone'] as String?,
  );
}

/// Whole days from [now]'s date to [target]'s date; negative once passed.
int daysUntil(DateTime target, DateTime now) {
  final a = DateTime.utc(now.year, now.month, now.day);
  final b = DateTime.utc(target.year, target.month, target.day);
  return b.difference(a).inDays;
}
