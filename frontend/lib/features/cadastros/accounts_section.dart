import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/accounts_providers.dart';
import '../../core/format/date_formatter.dart';
import '../../core/format/money_formatter.dart';
import '../../core/theme/tokens.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';
import '../../shared/list_states.dart';
import 'account_dialog.dart';
import 'account_labels.dart';

/// A seção Contas e cartões de Cadastros. Sem [canWrite], só a lista.
class AccountsSection extends ConsumerWidget {
  const AccountsSection({super.key, required this.canWrite});

  final bool canWrite;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: AppSizes.gap,
      children: [
        if (canWrite)
          Align(
            alignment: Alignment.centerRight,
            child: FocusRing(
              child: FilledButton(
                onPressed: () => showAccountDialog(context),
                child: const Text('+ Nova conta'),
              ),
            ),
          ),
        Expanded(
          child: switch (ref.watch(accountsProvider)) {
            // Na releitura o Riverpod mantém o erro anterior, só que carregando.
            AsyncError(isLoading: true) => const ListNote('Carregando…'),
            AsyncError(:final error) => ListFailure(
              message: apiErrorMessage(error),
              onRetry: () => ref.invalidate(accountsProvider),
            ),
            AsyncValue(:final value?) when value.isEmpty => const ListNote(
              'Nenhuma conta cadastrada.',
            ),
            AsyncValue(:final value?) => _List(value, canWrite: canWrite),
            _ => const ListNote('Carregando…'),
          },
        ),
      ],
    );
  }
}

class _List extends StatelessWidget {
  const _List(this.accounts, {required this.canWrite});

  final List<Account> accounts;
  final bool canWrite;

  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.topCenter,
    child: Card(
      margin: EdgeInsets.zero,
      child: ListView.separated(
        shrinkWrap: true,
        itemCount: accounts.length,
        separatorBuilder: (context, index) => const Divider(height: 1),
        itemBuilder: (context, index) => _Row(
          key: ValueKey(accounts[index].id),
          account: accounts[index],
          canWrite: canWrite,
        ),
      ),
    ),
  );
}

class _Row extends StatelessWidget {
  const _Row({super.key, required this.account, required this.canWrite});

  final Account account;
  final bool canWrite;

  /// Os dados da conta, como se veem e como se ouvem.
  Formatted get _details {
    Formatted same(String text) => Formatted(text, text);
    Formatted amount(String label, Formatted money, [String suffix = '']) =>
        Formatted(
          '$label ${money.display}$suffix',
          '$label ${money.spoken}$suffix',
        );

    final opening = account.openingBalance;
    final date = account.openingBalanceDate;
    final parts = [
      same(account.type.label),
      if (account.institution case final institution?) same(institution),
      if (account.externalRef case final reference?)
        same('Agência e conta $reference'),
      if (account.emergencyReserve) same('Reserva de emergência'),
      if (account.cards.isNotEmpty)
        same(
          'Finais ${account.cards.map((card) => card.lastDigits).join(', ')}',
        ),
      if (account.closingDay case final day?) same('Fecha dia $day'),
      if (account.dueDay case final day?) same('Vence dia $day'),
      if (account.creditLimit case final limit?)
        amount('Limite', formatMoney(limit, MoneyDisplay.absolute)),
      if (!opening.isZero || date != null)
        amount(
          'Saldo inicial',
          formatMoney(
            opening,
            // O sinal só aparece no saldo devedor.
            opening.isNegative ? MoneyDisplay.signed : MoneyDisplay.absolute,
          ),
          date == null ? '' : ' em ${formatDate(date)}',
        ),
      if (account.formats.isNotEmpty)
        same(account.formats.map((format) => format.label).join(', ')),
    ];
    return Formatted(
      parts.map((part) => part.display).join(' · '),
      parts.map((part) => part.spoken).join(', '),
    );
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.textTheme.bodySmall?.copyWith(
      color: theme.colorScheme.onSurfaceVariant,
    );
    final details = _details;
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
                          Text(account.name, style: theme.textTheme.bodyLarge),
                          Text(
                            details.display,
                            semanticsLabel: details.spoken,
                            style: muted,
                          ),
                        ],
                      ),
                    ),
                    if (!account.active) Text('Desativada', style: muted),
                  ],
                ),
              ),
            ),
            if (canWrite)
              FocusRing(
                child: TextButton(
                  onPressed: () => showAccountDialog(context, account: account),
                  child: Text(
                    'Editar',
                    semanticsLabel: 'Editar ${account.name}',
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
