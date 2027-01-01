import 'dart:async';

import 'package:core_theme/core_theme.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/design/tokens.dart';
import '../../../core/motion/motion.dart';
import '../../editor/widgets/controls.dart';
import '../models/widget_content.dart';
import '../providers/widget_providers.dart';
import '../services/engine.dart';

/// What the phone's place is called until the user renames it.
const _myLocation = 'My location';

/// Sets a place, by asking the phone or by searching: the app's in Settings,
/// one widget's in its editor.
class LocationControl extends ConsumerStatefulWidget {
  const LocationControl({
    super.key,
    required this.place,
    required this.onPicked,
    required this.onRenamed,
    this.note,
  });

  /// The place being replaced, or null while there is none.
  final City? place;
  final ValueChanged<City> onPicked;

  /// The same place under another name, at every keystroke.
  final ValueChanged<City> onRenamed;

  /// A sentence under "Use my location".
  final String? note;

  @override
  ConsumerState<LocationControl> createState() => _LocationControlState();
}

class _LocationControlState extends ConsumerState<LocationControl> {
  Timer? _debounce;

  /// Counts what was searched, as answers arrive in any order.
  int _asked = 0;
  List<City> _results = const [];

  /// Why the last search shows nothing.
  String? _message;

  bool _locating = false;

  /// Why the phone's last answer gave no place.
  LocateStatus? _refusal;

  @override
  void dispose() {
    _debounce?.cancel();
    super.dispose();
  }

  void _search(String query) {
    _debounce?.cancel();
    final asked = ++_asked;
    final wanted = query.trim();
    if (wanted.length < 2) {
      setState(() {
        _results = const [];
        _message = null;
      });
      return;
    }
    _debounce = Timer(const Duration(milliseconds: 400), () async {
      List<City> found = const [];
      String? message;
      try {
        found = await ref.read(weatherServiceProvider).searchCities(wanted);
        if (found.isEmpty) message = 'No place found for "$wanted".';
      } on Exception catch (e) {
        message = '$e';
      }
      if (!mounted || asked != _asked) return;
      setState(() {
        _results = found;
        _message = message;
      });
    });
  }

  /// Ends the search, so nothing still on its way replaces what was chosen.
  void _pick(City city) {
    _debounce?.cancel();
    _asked++;
    setState(() {
      _results = const [];
      _message = null;
      _refusal = null;
    });
    widget.onPicked(city);
  }

  Future<void> _locate() async {
    FocusScope.of(context).unfocus();
    setState(() {
      _locating = true;
      _refusal = null;
    });
    final place = widget.place;
    final answer = await ref
        .read(engineProvider)
        .locate(place != null && place.fromPhone ? place.name : _myLocation);
    if (!mounted) return;
    setState(() => _locating = false);
    if (answer.status == LocateStatus.found) {
      _pick(answer.city!);
    } else {
      setState(() => _refusal = answer.status);
    }
  }

  void _rename(String value) {
    final name = value.trim();
    if (name.isNotEmpty) widget.onRenamed(widget.place!.renamed(name));
  }

  /// What to say about a place the phone did not give, and the way on.
  (String, String, VoidCallback) _explain(LocateStatus status) {
    final engine = ref.read(engineProvider);
    return switch (status) {
      LocateStatus.denied => (
        'Tessera needs your approximate location to use it here.',
        'Ask again',
        _locate,
      ),
      LocateStatus.blocked => (
        'Location is not allowed for Tessera. Allow it in the app\'s '
            'permissions, then try again.',
        'Open app settings',
        engine.openAppSettings,
      ),
      LocateStatus.off => (
        'Location is switched off on this phone.',
        'Open location settings',
        engine.openLocationSettings,
      ),
      LocateStatus.noFix => (
        'The phone could not find where it is in time.',
        'Try again',
        _locate,
      ),
      LocateStatus.found => throw StateError('A found place needs no words'),
    };
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final c = SuiteColors.of(context);
    final place = widget.place;
    final refusal = _refusal == null ? null : _explain(_refusal!);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        TextButton.icon(
          onPressed: _locating ? null : _locate,
          icon: const Icon(Icons.my_location, size: 18),
          label: Text(_locating ? 'Finding you...' : 'Use my location'),
        ),
        if (widget.note case final note?)
          Text(note, style: theme.textTheme.bodySmall),
        if (refusal case (final words, final action, final onTap)) ...[
          Text(
            words,
            style: theme.textTheme.bodySmall?.copyWith(color: c.accent),
          ),
          QuietButton(label: action, onTap: onTap),
        ],
        if (place != null && place.fromPhone) ...[
          const SizedBox(height: Gap.s),
          TextFormField(
            initialValue: place.name,
            maxLength: 32,
            decoration: const InputDecoration(
              labelText: 'Name on widgets',
              counterText: '',
            ),
            onChanged: _rename,
          ),
        ],
        const SizedBox(height: Gap.s),
        TextField(
          decoration: InputDecoration(
            labelText: place == null
                ? 'Search a city, area or postcode'
                : 'Search another place',
            helperText: place == null
                ? null
                : [
                    place.name,
                    place.region,
                  ].where((p) => p.isNotEmpty).join(', '),
            helperMaxLines: 2,
            suffixIcon: place == null
                ? null
                : Pressable(
                    semanticLabel: 'Refresh weather',
                    onTap: () => ref.read(engineProvider).refreshWeather(place),
                    child: Icon(
                      Icons.refresh,
                      size: 20,
                      color: c.textSecondary,
                    ),
                  ),
          ),
          onChanged: _search,
        ),
        if (_message case final message?)
          Padding(
            padding: const EdgeInsets.only(top: Gap.s),
            child: Text(
              message,
              style: theme.textTheme.bodySmall?.copyWith(color: c.accent),
            ),
          ),
        AnimatedSize(
          duration: Motion.of(context, Motion.base),
          curve: Motion.ease,
          alignment: Alignment.topCenter,
          child: Column(
            children: [
              for (final city in _results)
                Pressable(
                  scale: 0.985,
                  onTap: () {
                    FocusScope.of(context).unfocus();
                    _pick(city);
                  },
                  child: Container(
                    width: double.infinity,
                    padding: const EdgeInsets.symmetric(vertical: Gap.m),
                    decoration: BoxDecoration(
                      border: Border(bottom: BorderSide(color: c.hairline)),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(city.name, style: theme.textTheme.titleSmall),
                        Text(city.region, style: theme.textTheme.bodySmall),
                      ],
                    ),
                  ),
                ),
            ],
          ),
        ),
      ],
    );
  }
}
