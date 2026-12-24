import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/accounts_providers.dart';
import '../../core/format/date_formatter.dart';
import '../../core/format/money_formatter.dart';
import 'account_dialog.dart';
import 'account_labels.dart';
import 'cadastro_section.dart';

/// A seção Contas e cartões de Cadastros. Sem [canWrite], só a lista.
class AccountsSection extends ConsumerWidget {
  const AccountsSection({super.key, required this.canWrite});

  final bool canWrite;

  @override
  Widget build(BuildContext context, WidgetRef ref) => CadastroSection<Account>(
    newLabel: '+ Nova conta',
    onNew: canWrite ? () => showAccountDialog(context) : null,
    items: ref.watch(accountsProvider),
    onRetry: () => ref.invalidate(accountsProvider),
    emptyText: 'Nenhuma conta cadastrada.',
    itemBuilder: (account) =>
        _Row(key: ValueKey(account.id), account: account, canWrite: canWrite),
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
    final details = _details;
    return CadastroRow(
      name: account.name,
      details: details.display,
      spokenDetails: details.spoken,
      inactiveLabel: account.active ? null : 'Desativada',
      onEdit: canWrite
          ? () => showAccountDialog(context, account: account)
          : null,
    );
  }
}
