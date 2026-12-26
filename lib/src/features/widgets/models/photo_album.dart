/// The photos one photo widget shows, as the native store keeps them
/// (android/.../data/Photos.kt). Newest first.
class PhotoAlbum {
  const PhotoAlbum({
    required this.photos,
    required this.caption,
    required this.max,
  });

  final List<AlbumPhoto> photos;
  final String caption;

  /// Most photos the album holds.
  final int max;

  bool get isFull => photos.length >= max;

  PhotoAlbum copyWith({List<AlbumPhoto>? photos, String? caption}) =>
      PhotoAlbum(
        photos: photos ?? this.photos,
        caption: caption ?? this.caption,
        max: max,
      );

  Map<String, Object> toJson() => {
    'photos': [for (final p in photos) p.toJson()],
    'caption': caption,
    'max': max,
  };

  factory PhotoAlbum.fromJson(Map<String, dynamic> json) => PhotoAlbum(
    photos: [
      for (final p in json['photos'] as List<dynamic>)
        AlbumPhoto.fromJson(p as Map<String, dynamic>),
    ],
    caption: json['caption'] as String,
    max: json['max'] as int,
  );
}

class AlbumPhoto {
  const AlbumPhoto({
    required this.id,
    required this.width,
    required this.height,
    required this.date,
  });

  /// Reads the encrypted copy through `Engine.photoBytes`.
  final String id;
  final int width;
  final int height;
  final DateTime date;

  Map<String, Object> toJson() => {
    'id': id,
    'width': width,
    'height': height,
    'date': date.toIso8601String().substring(0, 10),
  };

  factory AlbumPhoto.fromJson(Map<String, dynamic> json) => AlbumPhoto(
    id: json['id'] as String,
    width: json['width'] as int,
    height: json['height'] as int,
    date: DateTime.parse(json['date'] as String),
  );
}
