import 'dart:convert';
import 'dart:typed_data';

import 'photo_album.dart';

/// One thing the editor asks the user for (data/ContentStore.kt).
enum ContentField {
  city('Choose a city first'),
  note('Write something first'),
  quotes('Add a quote first'),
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
    // The built-in quotes need nothing from the user.
    quotes => !content.ownQuotes || content.quotes.isNotEmpty,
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
    this.ownQuotes = false,
    this.quotes = const [],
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

  /// Whether the daily quotation is drawn from [quotes] rather than the
  /// built-in set.
  final bool ownQuotes;
  final List<OwnQuote> quotes;

  WidgetContent copyWith({
    PhotoAlbum? album,
    String? note,
    String? noteAuthor,
    String? countdownTitle,
    DateTime? countdownDate,
    DateTime? countdownStart,
    List<CountdownEvent>? events,
    List<ChecklistItem>? checklist,
    bool? ownQuotes,
    List<OwnQuote>? quotes,
  }) => WidgetContent(
    album: album ?? this.album,
    note: note ?? this.note,
    noteAuthor: noteAuthor ?? this.noteAuthor,
    countdownTitle: countdownTitle ?? this.countdownTitle,
    countdownDate: countdownDate ?? this.countdownDate,
    countdownStart: countdownStart ?? this.countdownStart,
    events: events ?? this.events,
    checklist: checklist ?? this.checklist,
    city: city,
    ownQuotes: ownQuotes ?? this.ownQuotes,
    quotes: quotes ?? this.quotes,
  );

  /// Shows [value], or with none follows the app's place.
  WidgetContent withCity(City? value) => WidgetContent(
    album: album,
    note: note,
    noteAuthor: noteAuthor,
    countdownTitle: countdownTitle,
    countdownDate: countdownDate,
    countdownStart: countdownStart,
    events: events,
    checklist: checklist,
    city: value,
    ownQuotes: ownQuotes,
    quotes: quotes,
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
    'ownQuotes': ownQuotes,
    'quotes': [for (final q in quotes) q.toJson()],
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
    ownQuotes: json['ownQuotes'] as bool? ?? false,
    quotes: [
      for (final q in (json['quotes'] as List<dynamic>? ?? const []))
        OwnQuote.fromJson(q as Map<String, dynamic>),
    ],
  );
}

/// One of the user's own quotes.
class OwnQuote {
  const OwnQuote(this.text, [this.author]);
  final String text;
  final String? author;

  Map<String, Object?> toJson() => {'text': text, 'author': author};

  factory OwnQuote.fromJson(Map<String, dynamic> json) =>
      OwnQuote(json['text'] as String, json['author'] as String?);

  @override
  bool operator ==(Object other) =>
      other is OwnQuote && other.text == text && other.author == author;
  @override
  int get hashCode => Object.hash(text, author);
}

/// One quote per line, with its author after the last `|`. Lines without a
/// quote are skipped.
List<OwnQuote> parseQuotes(String source) {
  final quotes = <OwnQuote>[];
  for (final line in const LineSplitter().convert(source)) {
    final bar = line.lastIndexOf('|');
    final text = (bar < 0 ? line : line.substring(0, bar)).trim();
    final author = bar < 0 ? '' : line.substring(bar + 1).trim();
    if (text.isNotEmpty) {
      quotes.add(OwnQuote(text, author.isEmpty ? null : author));
    }
  }
  return quotes;
}

/// [quotes] as [parseQuotes] reads them.
String formatQuotes(List<OwnQuote> quotes) => [
  for (final q in quotes)
    if (q.author != null)
      '${q.text} | ${q.author}'
    // A closing bar keeps one inside the quote from naming an author.
    else if (q.text.contains('|'))
      '${q.text} |'
    else
      q.text,
].join('\n');

/// The quotes of a UTF-8 text file, with or without a byte order mark. Throws a
/// [FormatException] that says what is wrong with any other file.
List<OwnQuote> quotesFromFile(Uint8List bytes) {
  const notText = FormatException('That file is not UTF-8 text');
  final String text;
  try {
    text = utf8.decode(bytes);
  } on FormatException {
    throw notText;
  }
  if (text.contains('\u0000')) throw notText;
  final quotes = parseQuotes(text);
  if (quotes.isEmpty) throw const FormatException('That file holds no quote');
  return quotes;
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
    this.fromPhone = false,
  });

  final String name;
  final String region;
  final double latitude;
  final double longitude;

  /// The city's time zone, such as Europe/Lisbon. Null in content saved before
  /// cities carried one, and where the city search knows none.
  final String? zone;

  /// Whether the phone said this is where it is, rather than the user picking
  /// it in the search. Places saved before that could happen were all picked.
  final bool fromPhone;

  City renamed(String name) => City(
    name: name,
    region: region,
    latitude: latitude,
    longitude: longitude,
    zone: zone,
    fromPhone: fromPhone,
  );

  Map<String, Object?> toJson() => {
    'name': name,
    'region': region,
    'latitude': latitude,
    'longitude': longitude,
    'zone': zone,
    'fromPhone': fromPhone,
  };

  factory City.fromJson(Map<String, dynamic> json) => City(
    name: json['name'] as String,
    region: json['region'] as String,
    latitude: (json['latitude'] as num).toDouble(),
    longitude: (json['longitude'] as num).toDouble(),
    zone: json['zone'] as String?,
    fromPhone: json['fromPhone'] as bool? ?? false,
  );
}

/// Whole days from [now]'s date to [target]'s date; negative once passed.
int daysUntil(DateTime target, DateTime now) {
  final a = DateTime.utc(now.year, now.month, now.day);
  final b = DateTime.utc(target.year, target.month, target.day);
  return b.difference(a).inDays;
}
