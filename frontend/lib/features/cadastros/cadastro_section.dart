import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/theme/tokens.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';
import '../../shared/list_states.dart';

/// Uma seção de Cadastros: o botão de novo, só quando há [onNew], e a lista
/// com os estados da leitura.
class CadastroSection<T> extends StatelessWidget {
  const CadastroSection({
    super.key,
    required this.newLabel,
    required this.onNew,
    required this.items,
    required this.onRetry,
    required this.emptyText,
    required this.itemBuilder,
  });

  final String newLabel;
  final VoidCallback? onNew;
  final AsyncValue<List<T>> items;
  final VoidCallback onRetry;
  final String emptyText;
  final Widget Function(T item) itemBuilder;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    spacing: AppSizes.gap,
    children: [
      if (onNew != null)
        Align(
          alignment: Alignment.centerRight,
          child: FocusRing(
            child: FilledButton(onPressed: onNew, child: Text(newLabel)),
          ),
        ),
      Expanded(
        child: switch (items) {
          // Na releitura o Riverpod mantém o erro anterior, só que carregando.
          AsyncError(isLoading: true) => const ListNote('Carregando…'),
          AsyncError(:final error) => ListFailure(
            message: apiErrorMessage(error),
            onRetry: onRetry,
          ),
          AsyncValue(:final value?) when value.isEmpty => ListNote(emptyText),
          AsyncValue(:final value?) => Align(
            alignment: Alignment.topCenter,
            child: Card(
              margin: EdgeInsets.zero,
              child: ListView.separated(
                shrinkWrap: true,
                itemCount: value.length,
                separatorBuilder: (context, index) => const Divider(height: 1),
                itemBuilder: (context, index) => itemBuilder(value[index]),
              ),
            ),
          ),
          _ => const ListNote('Carregando…'),
        },
      ),
    ],
  );
}

/// Um item da lista: nome, dados, situação e, só quando há [onEdit], o Editar.
class CadastroRow extends StatelessWidget {
  const CadastroRow({
    super.key,
    required this.name,
    required this.details,
    this.spokenDetails,
    required this.inactiveLabel,
    required this.onEdit,
  });

  final String name;
  final String details;

  /// Como os dados se ouvem, quando difere de como se veem.
  final String? spokenDetails;

  /// Nulo quando o item está ativo.
  final String? inactiveLabel;
  final VoidCallback? onEdit;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.textTheme.bodySmall?.copyWith(
      color: theme.colorScheme.onSurfaceVariant,
    );
    return Semantics(
      container: true,
      explicitChildNodes: true,
      child: Padding(
        padding: const EdgeInsets.all(AppSizes.gap),
        child: Row(
          spacing: AppSizes.gap,
          children: [
            // Nome, dados e situação são lidos juntos.
            Expanded(
              child: MergeSemantics(
                child: Row(
                  spacing: AppSizes.gap,
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(name, style: theme.textTheme.bodyLarge),
                          Text(
                            details,
                            semanticsLabel: spokenDetails,
                            style: muted,
                          ),
                        ],
                      ),
                    ),
                    if (inactiveLabel case final label?)
                      Text(label, style: muted),
                  ],
                ),
              ),
            ),
            if (onEdit != null)
              FocusRing(
                child: TextButton(
                  onPressed: onEdit,
                  child: Text('Editar', semanticsLabel: 'Editar $name'),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
