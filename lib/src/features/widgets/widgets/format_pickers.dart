import 'package:flutter/material.dart';

import '../../../core/design/tokens.dart';
import '../../editor/widgets/controls.dart';
import '../models/catalog.dart';

/// A picker for each of [formats], under its name: the app's formats in
/// Settings and a widget's own in its editor.
class FormatPickers extends StatelessWidget {
  const FormatPickers({
    super.key,
    required this.formats,
    required this.selected,
    required this.onSelected,
  });

  /// Each with the options to offer here.
  final List<ChoiceToggle> formats;
  final String Function(ChoiceToggle format) selected;
  final void Function(ChoiceToggle format, String value) onSelected;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      for (final format in formats)
        Padding(
          padding: const EdgeInsets.symmetric(vertical: Gap.s),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(format.label, style: Theme.of(context).textTheme.bodyMedium),
              const SizedBox(height: Gap.s),
              OptionPicker(
                options: format.options,
                selected: selected(format),
                onSelected: (v) => onSelected(format, v),
                wraps: true,
              ),
            ],
          ),
        ),
    ],
  );
}
