import 'package:core_theme/core_theme.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/design/tokens.dart';
import '../../../core/motion/motion.dart';
import '../../widgets/models/photo_album.dart';
import '../../widgets/providers/widget_providers.dart';
import 'controls.dart';

/// The photos of the widget being edited: add, remove, caption.
class PhotoControls extends ConsumerStatefulWidget {
  const PhotoControls({super.key, required this.target});
  final EditTarget target;

  @override
  ConsumerState<PhotoControls> createState() => _PhotoControlsState();
}

class _PhotoControlsState extends ConsumerState<PhotoControls> {
  bool _busy = false;

  void _edit(PhotoAlbum Function(PhotoAlbum) change) => ref
      .read(contentProvider(widget.target).notifier)
      .edit((c) => c.copyWith(album: change(c.album)));

  Future<void> _add(int free) async {
    setState(() => _busy = true);
    try {
      final picked = await ref.read(engineProvider).pickPhotos(free);
      if (mounted && picked.isNotEmpty) {
        _edit((a) => a.copyWith(photos: [...picked, ...a.photos]));
      }
    } on PlatformException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Could not add that photo: ${e.message}')),
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final album = ref.watch(contentProvider(widget.target)).requireValue.album;
    final theme = Theme.of(context);
    return Section(
      title: 'Photos',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            height: 72,
            child: ListView(
              scrollDirection: Axis.horizontal,
              physics: const BouncingScrollPhysics(),
              children: [
                if (!album.isFull)
                  _AddTile(
                    busy: _busy,
                    onTap: () => _add(album.max - album.photos.length),
                  ),
                for (final p in album.photos)
                  _Thumb(
                    photo: p,
                    onRemove: _busy
                        ? null
                        : () => _edit(
                            (a) => a.copyWith(
                              photos: [
                                for (final o in a.photos)
                                  if (o.id != p.id) o,
                              ],
                            ),
                          ),
                  ),
              ],
            ),
          ),
          const SizedBox(height: 8),
          Text(
            album.photos.isEmpty
                ? 'Choose up to ${album.max} photos. Tessera keeps a '
                      'small private copy of each; nothing else on your '
                      'phone is read.'
                : '${album.photos.length} of ${album.max}',
            style: theme.textTheme.bodySmall,
          ),
          const SizedBox(height: Gap.m),
          TextFormField(
            initialValue: album.caption,
            maxLength: 40,
            decoration: const InputDecoration(
              labelText: 'Caption (optional)',
              helperText: 'Shown when a design’s caption is set to Caption',
            ),
            onChanged: (v) => _edit((a) => a.copyWith(caption: v.trim())),
          ),
        ],
      ),
    );
  }
}

class _AddTile extends StatelessWidget {
  const _AddTile({required this.busy, required this.onTap});
  final bool busy;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final c = SuiteColors.of(context);
    return Padding(
      padding: const EdgeInsets.only(right: Gap.s),
      child: Pressable(
        semanticLabel: 'Add photos',
        onTap: busy ? null : onTap,
        child: Container(
          width: 72,
          decoration: BoxDecoration(
            color: c.surface,
            borderRadius: BorderRadius.circular(Radii.s + 2),
            border: Border.all(color: c.hairline),
          ),
          child: Center(
            child: busy
                ? const SizedBox.square(
                    dimension: 20,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : Icon(
                    Icons.add_photo_alternate_outlined,
                    color: c.textPrimary,
                  ),
          ),
        ),
      ),
    );
  }
}

class _Thumb extends ConsumerWidget {
  const _Thumb({required this.photo, required this.onRemove});
  final AlbumPhoto photo;
  final VoidCallback? onRemove;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final jpeg = ref.watch(photoBytesProvider(photo.id)).valueOrNull;
    final dpr = MediaQuery.devicePixelRatioOf(context);
    final c = SuiteColors.of(context);
    return Padding(
      padding: const EdgeInsets.only(right: Gap.s),
      child: Stack(
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(Radii.s + 2),
            child: jpeg == null
                ? SizedBox(
                    width: 72,
                    height: 72,
                    child: ColoredBox(color: c.surfaceAlt),
                  )
                : Image.memory(
                    jpeg,
                    width: 72,
                    height: 72,
                    fit: BoxFit.cover,
                    cacheWidth: (72 * dpr).round(),
                  ),
          ),
          Positioned(
            top: 4,
            right: 4,
            child: Pressable(
              scale: 0.85,
              semanticLabel: 'Remove',
              onTap: onRemove,
              child: Container(
                width: 22,
                height: 22,
                decoration: BoxDecoration(
                  color: c.background.withValues(alpha: 0.85),
                  shape: BoxShape.circle,
                ),
                child: Icon(Icons.close, size: 13, color: c.textPrimary),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
