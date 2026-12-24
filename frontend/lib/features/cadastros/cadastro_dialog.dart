import 'package:material_ui/material_ui.dart';

import '../../core/api/api_failure.dart';
import '../../core/theme/tokens.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';

/// A mensagem do backend para o campo, quando a validação o recusou.
String? apiFieldError(Object? error, String field) => switch (error) {
  ApiFailure(:final errors) =>
    errors.where((error) => error.field == field).firstOrNull?.message,
  _ => null,
};

/// A moldura do formulário de um cadastro: os campos, o erro da gravação,
/// Cancelar e Salvar. Enquanto [saving], não fecha.
class CadastroDialog extends StatelessWidget {
  const CadastroDialog({
    super.key,
    required this.title,
    required this.saving,
    required this.onSave,
    required this.error,
    required this.fields,
    this.afterError = const [],
    this.contentKey,
  });

  final String title;
  final bool saving;
  final VoidCallback onSave;

  /// O que a última gravação devolveu; nulo sem falha.
  final Object? error;

  final List<Widget> fields;
  final List<Widget> afterError;

  /// Muda para os campos recomeçarem.
  final Key? contentKey;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return PopScope(
      canPop: !saving,
      child: AlertDialog(
        title: Text(title),
        scrollable: true,
        content: ConstrainedBox(
          constraints: const BoxConstraints(
            minWidth: AppSizes.dialogMinWidth,
            maxWidth: AppSizes.dialogMaxWidth,
          ),
          child: Column(
            key: contentKey,
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: AppSizes.gap,
            children: [
              ...fields,
              if (error case final error?)
                Semantics(
                  liveRegion: true,
                  child: Text(
                    apiErrorMessage(error),
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.error,
                    ),
                  ),
                ),
              ...afterError,
            ],
          ),
        ),
        actions: [
          FocusRing(
            child: TextButton(
              onPressed: saving ? null : () => Navigator.of(context).pop(),
              child: const Text('Cancelar'),
            ),
          ),
          FocusRing(
            child: FilledButton(
              onPressed: saving ? null : onSave,
              child: const Text('Salvar'),
            ),
          ),
        ],
      ),
    );
  }
}

/// O interruptor que desativa ou reativa um cadastro já gravado.
class ActiveSwitch extends StatelessWidget {
  const ActiveSwitch({
    super.key,
    required this.label,
    required this.value,
    required this.onChanged,
  });

  final String label;
  final bool value;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) => FocusRing(
    child: SwitchListTile(
      title: Text(label),
      contentPadding: EdgeInsets.zero,
      value: value,
      onChanged: onChanged,
    ),
  );
}
