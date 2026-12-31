import 'dart:async';

import 'package:core_theme/core_theme.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/intl.dart';

import '../../../core/design/tokens.dart';
import '../../../core/motion/motion.dart';
import '../../widgets/models/widget_content.dart';
import '../../widgets/providers/widget_providers.dart';
import 'controls.dart';
import 'photo_controls.dart';

/// Controls for what a design shows of the user's own (a city, a note, a
/// date). The editor places them above the style controls, each as its own
/// [Section].
List<Widget> contentControls(List<ContentField> asks, EditTarget target) => [
  for (final field in asks)
    switch (field) {
      ContentField.city => WeatherControls(target: target),
      ContentField.note => NoteControls(target: target),
      ContentField.quotes => QuotesControls(target: target),
      ContentField.checklist => ChecklistControls(target: target),
      ContentField.date => CountdownControls(target: target),
      ContentField.events => EventsControls(target: target),
      ContentField.photos => PhotoControls(target: target),
    },
];

/// Asks for a day. A closing dialog hands the focus back to the field that had
/// it, whose keyboard would then cover the editor's main button, so the field
/// gives it up first; unfocusing the scope would leave the field remembered.
Future<DateTime?> _askDate(BuildContext context, DateTime? initial) {
  FocusManager.instance.primaryFocus?.unfocus();
  final now = DateTime.now();
  return showDatePicker(
    context: context,
    initialDate: initial ?? now,
    firstDate: DateTime(now.year - 5),
    lastDate: DateTime(now.year + 50),
  );
}

class NoteControls extends ConsumerWidget {
  const NoteControls({super.key, required this.target});
  final EditTarget target;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final content = ref.read(contentProvider(target)).requireValue;
    final notifier = ref.read(contentProvider(target).notifier);
    return Section(
      title: 'Note',
      child: Column(
        children: [
          TextFormField(
            initialValue: content.note,
            minLines: 1,
            maxLines: 3,
            maxLength: 120,
            decoration: const InputDecoration(labelText: 'Text'),
            onChanged: (v) => notifier.edit((c) => c.copyWith(note: v)),
          ),
          const SizedBox(height: Gap.s),
          TextFormField(
            initialValue: content.noteAuthor,
            decoration: const InputDecoration(
              labelText: 'Attribution (optional)',
            ),
            onChanged: (v) => notifier.edit((c) => c.copyWith(noteAuthor: v)),
          ),
        ],
      ),
    );
  }
}

/// Whose quotations a daily quote shows, and the user's own as text.
class QuotesControls extends ConsumerStatefulWidget {
  const QuotesControls({super.key, required this.target});
  final EditTarget target;

  @override
  ConsumerState<QuotesControls> createState() => _QuotesControlsState();
}

class _QuotesControlsState extends ConsumerState<QuotesControls> {
  late final _text = TextEditingController(
    text: formatQuotes(
      ref.read(contentProvider(widget.target)).requireValue.quotes,
    ),
  );

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  void _edit(WidgetContent Function(WidgetContent) change) =>
      ref.read(contentProvider(widget.target).notifier).edit(change);

  Future<void> _pickFile() async {
    final messenger = ScaffoldMessenger.of(context);
    void tell(String message) =>
        messenger.showSnackBar(SnackBar(content: Text(message)));
    final List<OwnQuote> quotes;
    try {
      final bytes = await ref.read(engineProvider).pickText();
      if (bytes == null || !mounted) return;
      quotes = quotesFromFile(bytes);
    } on PlatformException catch (e) {
      tell('Could not read that file: ${e.message}');
      return;
    } on FormatException catch (e) {
      tell(e.message);
      return;
    }
    _text.text = formatQuotes(quotes);
    _edit((c) => c.copyWith(quotes: quotes));
  }

  @override
  Widget build(BuildContext context) {
    final own = ref
        .watch(contentProvider(widget.target))
        .requireValue
        .ownQuotes;
    return Section(
      title: 'Quotes',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          PillSelector(
            options: const {false: 'Built-in', true: 'My own'},
            selected: own,
            onSelected: (v) => _edit((c) => c.copyWith(ownQuotes: v)),
          ),
          if (own) ...[
            const SizedBox(height: Gap.m),
            Text(
              'One quote per line. To add an author, put | and the name '
              'after the quote',
              style: Theme.of(context).textTheme.bodySmall,
            ),
            const SizedBox(height: Gap.s),
            TextField(
              controller: _text,
              minLines: 4,
              maxLines: 10,
              keyboardType: TextInputType.multiline,
              decoration: const InputDecoration(
                labelText: 'Your quotes',
                alignLabelWithHint: true,
              ),
              onChanged: (v) =>
                  _edit((c) => c.copyWith(quotes: parseQuotes(v))),
            ),
            QuietButton(label: 'Choose a text file', onTap: _pickFile),
          ],
        ],
      ),
    );
  }
}

class CountdownControls extends ConsumerWidget {
  const CountdownControls({super.key, required this.target});
  final EditTarget target;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final content = ref.watch(contentProvider(target)).requireValue;
    final notifier = ref.read(contentProvider(target).notifier);
    final theme = Theme.of(context);
    final c = SuiteColors.of(context);
    final date = content.countdownDate;
    return Section(
      title: 'Countdown',
      child: Column(
        children: [
          TextFormField(
            initialValue: content.countdownTitle,
            maxLength: 32,
            decoration: const InputDecoration(labelText: 'Title'),
            onChanged: (v) =>
                notifier.edit((c) => c.copyWith(countdownTitle: v)),
          ),
          const SizedBox(height: Gap.s),
          Pressable(
            onTap: () async {
              final picked = await _askDate(context, date);
              if (picked != null) {
                notifier.edit(
                  (c) => c.withCountdownDate(picked, DateTime.now()),
                );
              }
            },
            child: Container(
              height: 52,
              padding: const EdgeInsets.symmetric(horizontal: Gap.l),
              decoration: BoxDecoration(
                color: c.surface,
                borderRadius: BorderRadius.circular(Radii.s),
                border: Border.all(color: c.hairline),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Text('Date', style: theme.textTheme.bodyMedium),
                  ),
                  AnimatedSwitcher(
                    duration: Motion.of(context, Motion.base),
                    child: Text(
                      date == null
                          ? 'Choose'
                          : DateFormat('d MMM y').format(date),
                      key: ValueKey(date),
                      style: theme.textTheme.labelMedium!.copyWith(
                        color: c.textPrimary,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class WeatherControls extends ConsumerStatefulWidget {
  const WeatherControls({super.key, required this.target});
  final EditTarget target;

  @override
  ConsumerState<WeatherControls> createState() => _WeatherControlsState();
}

class _WeatherControlsState extends ConsumerState<WeatherControls> {
  Timer? _debounce;

  /// Counts what was asked, as answers arrive in any order.
  int _asked = 0;
  List<City> _results = const [];
  String? _error;

  @override
  void dispose() {
    _debounce?.cancel();
    super.dispose();
  }

  void _search(String query) {
    _debounce?.cancel();
    final asked = ++_asked;
    if (query.trim().length < 2) {
      setState(() => _results = const []);
      return;
    }
    _debounce = Timer(const Duration(milliseconds: 400), () async {
      try {
        final found = await ref
            .read(weatherServiceProvider)
            .searchCities(query.trim());
        if (!mounted || asked != _asked) return;
        setState(() {
          _results = found;
          _error = null;
        });
      } on Exception catch (e) {
        if (mounted && asked == _asked) setState(() => _error = '$e');
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final c = SuiteColors.of(context);
    final city = ref.watch(contentProvider(widget.target)).requireValue.city;
    return Section(
      title: 'Location',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          TextField(
            decoration: InputDecoration(
              labelText: city == null ? 'Search a city' : 'Change city',
              helperText: city == null ? null : '${city.name}, ${city.region}',
              suffixIcon: city == null
                  ? null
                  : Pressable(
                      semanticLabel: 'Refresh weather',
                      onTap: () =>
                          ref.read(engineProvider).refreshWeather(city),
                      child: Icon(
                        Icons.refresh,
                        size: 20,
                        color: c.textSecondary,
                      ),
                    ),
            ),
            onChanged: _search,
          ),
          if (_error != null)
            Padding(
              padding: const EdgeInsets.only(top: Gap.s),
              child: Text(
                _error!,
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
                      _debounce?.cancel();
                      _asked++;
                      setState(() => _results = const []);
                      ref
                          .read(contentProvider(widget.target).notifier)
                          .edit((content) => content.copyWith(city: city));
                      ref.read(engineProvider).refreshWeather(city);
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
      ),
    );
  }
}

/// A removable line in a content list: [child] plus a close affordance.
class _ListRow extends StatelessWidget {
  const _ListRow({
    required this.child,
    required this.onRemove,
    this.onTap,
    this.leading,
  });

  final Widget child;
  final VoidCallback onRemove;
  final VoidCallback? onTap;
  final Widget? leading;

  @override
  Widget build(BuildContext context) {
    final c = SuiteColors.of(context);
    return Pressable(
      scale: 0.985,
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(vertical: Gap.s),
        decoration: BoxDecoration(
          border: Border(bottom: BorderSide(color: c.hairline)),
        ),
        child: Row(
          children: [
            if (leading != null) ...[leading!, const SizedBox(width: Gap.m)],
            Expanded(child: child),
            Pressable(
              scale: 0.85,
              semanticLabel: 'Remove',
              onTap: onRemove,
              child: Padding(
                padding: const EdgeInsets.all(Gap.s),
                child: Icon(Icons.close, size: 18, color: c.textSecondary),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// The other dates of a design that lists several.
class EventsControls extends ConsumerStatefulWidget {
  const EventsControls({super.key, required this.target});
  final EditTarget target;

  @override
  ConsumerState<EventsControls> createState() => _EventsControlsState();
}

class _EventsControlsState extends ConsumerState<EventsControls> {
  final _title = TextEditingController();
  DateTime? _date;

  @override
  void dispose() {
    _title.dispose();
    super.dispose();
  }

  Future<void> _pickDate() async {
    final picked = await _askDate(context, _date);
    if (picked != null) setState(() => _date = picked);
  }

  void _add() {
    final title = _title.text.trim();
    final date = _date;
    if (title.isEmpty || date == null) return;
    ref
        .read(contentProvider(widget.target).notifier)
        .edit(
          (c) => c.copyWith(
            events: [
              ...c.events,
              CountdownEvent(title: title, date: date),
            ],
          ),
        );
    _title.clear();
    setState(() => _date = null);
  }

  void _remove(int index) => ref
      .read(contentProvider(widget.target).notifier)
      .edit((c) => c.copyWith(events: [...c.events]..removeAt(index)));

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final events = ref
        .watch(contentProvider(widget.target))
        .requireValue
        .events;
    final format = DateFormat('d MMM y');
    return Section(
      title: 'More dates',
      child: Column(
        children: [
          AnimatedSize(
            duration: Motion.of(context, Motion.base),
            curve: Motion.ease,
            alignment: Alignment.topCenter,
            child: Column(
              children: [
                for (final (i, e) in events.indexed)
                  _ListRow(
                    onRemove: () => _remove(i),
                    child: Row(
                      children: [
                        Expanded(
                          child: Text(
                            e.title,
                            style: theme.textTheme.titleSmall,
                          ),
                        ),
                        Text(
                          format.format(e.date),
                          style: theme.textTheme.labelMedium,
                        ),
                      ],
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(height: Gap.m),
          TextField(
            controller: _title,
            maxLength: 32,
            decoration: const InputDecoration(labelText: 'Event'),
            onSubmitted: (_) => _add(),
          ),
          Row(
            children: [
              ChoicePill(
                label: _date == null ? 'Pick date' : format.format(_date!),
                selected: _date != null,
                onTap: _pickDate,
              ),
              const Spacer(),
              ChoicePill(label: 'Add', selected: true, onTap: _add),
            ],
          ),
        ],
      ),
    );
  }
}

/// Items for the checklist note; the checked state is toggled here.
class ChecklistControls extends ConsumerStatefulWidget {
  const ChecklistControls({super.key, required this.target});
  final EditTarget target;

  @override
  ConsumerState<ChecklistControls> createState() => _ChecklistControlsState();
}

class _ChecklistControlsState extends ConsumerState<ChecklistControls> {
  final _text = TextEditingController();

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  void _add() {
    final text = _text.text.trim();
    if (text.isEmpty) return;
    ref
        .read(contentProvider(widget.target).notifier)
        .edit(
          (c) => c.copyWith(
            checklist: [
              ...c.checklist,
              ChecklistItem(text: text),
            ],
          ),
        );
    _text.clear();
  }

  void _toggle(int index) => ref
      .read(contentProvider(widget.target).notifier)
      .edit(
        (c) => c.copyWith(
          checklist: [
            for (final (i, item) in c.checklist.indexed)
              i == index ? item.toggled() : item,
          ],
        ),
      );

  void _remove(int index) => ref
      .read(contentProvider(widget.target).notifier)
      .edit((c) => c.copyWith(checklist: [...c.checklist]..removeAt(index)));

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final c = SuiteColors.of(context);
    final items = ref
        .watch(contentProvider(widget.target))
        .requireValue
        .checklist;
    return Section(
      title: 'Checklist items',
      child: Column(
        children: [
          AnimatedSize(
            duration: Motion.of(context, Motion.base),
            curve: Motion.ease,
            alignment: Alignment.topCenter,
            child: Column(
              children: [
                for (final (i, item) in items.indexed)
                  _ListRow(
                    onTap: () => _toggle(i),
                    onRemove: () => _remove(i),
                    leading: AnimatedContainer(
                      duration: Motion.of(context, Motion.base),
                      curve: Curves.easeOutBack,
                      width: 20,
                      height: 20,
                      decoration: BoxDecoration(
                        color: item.done ? c.textPrimary : Colors.transparent,
                        borderRadius: BorderRadius.circular(6),
                        border: Border.all(
                          color: item.done ? c.textPrimary : c.border,
                          width: 1.5,
                        ),
                      ),
                      child: item.done
                          ? Icon(Icons.check, size: 14, color: c.background)
                          : null,
                    ),
                    child: AnimatedDefaultTextStyle(
                      duration: Motion.of(context, Motion.base),
                      style: theme.textTheme.bodyMedium!.copyWith(
                        color: item.done ? c.textSecondary : c.textPrimary,
                        decoration: item.done
                            ? TextDecoration.lineThrough
                            : TextDecoration.none,
                      ),
                      child: Text(item.text),
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(height: Gap.m),
          TextField(
            controller: _text,
            maxLength: 60,
            decoration: InputDecoration(
              labelText: 'New item',
              suffixIcon: Pressable(
                semanticLabel: 'Add',
                onTap: _add,
                child: Icon(Icons.add, color: c.textPrimary),
              ),
            ),
            onSubmitted: (_) => _add(),
          ),
        ],
      ),
    );
  }
}
