import 'package:material_ui/material_ui.dart';

import '../../core/theme/tokens.dart';

/// O campo de um diálogo de cadastro.
InputDecoration dialogDecoration({String? helper, String? error}) =>
    InputDecoration(
      isDense: true,
      constraints: const BoxConstraints(minHeight: AppSizes.dialogFieldHeight),
      helperText: helper,
      helperMaxLines: 2,
      errorText: error,
      errorMaxLines: 2,
    );

/// O rótulo acima do campo (DESIGN.md), lido junto com ele.
class Labeled extends StatelessWidget {
  const Labeled(this.label, this.field, {super.key});

  final String label;
  final Widget field;

  @override
  Widget build(BuildContext context) => MergeSemantics(
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(label, style: Theme.of(context).textTheme.bodySmall),
        field,
      ],
    ),
  );
}
