/// As contas e os cartões: `GET /api/accounts` e as gravações do recurso.
library;

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../money/money.dart';
import 'api_client_provider.dart';
import 'invalidation.dart';

/// Os tipos de conta, com o nome que a API usa.
enum AccountType {
  checking('CHECKING'),
  creditCard('CREDIT_CARD'),
  investment('INVESTMENT'),
  cash('CASH');

  const AccountType(this.wire);

  final String wire;
}

/// Os formatos de importação e o tipo de conta de cada um.
enum ImportFormat {
  itauCheckingPdf('ITAU_CHECKING_PDF', AccountType.checking),
  itauCheckingOfx('ITAU_CHECKING_OFX', AccountType.checking),
  itauCardPdf('ITAU_CARD_PDF', AccountType.creditCard),
  c6CardPdf('C6_CARD_PDF', AccountType.creditCard);

  const ImportFormat(this.wire, this.accountType);

  final String wire;
  final AccountType accountType;
}

/// Um plástico ou cartão virtual de uma conta de cartão.
final class AccountCard {
  const AccountCard({
    required this.id,
    required this.lastDigits,
    this.memberId,
    this.label,
  });

  factory AccountCard.fromJson(Map<String, dynamic> json) => AccountCard(
    id: json['id'] as int,
    lastDigits: json['lastDigits'] as String,
    memberId: json['memberId'] as int?,
    label: json['label'] as String?,
  );

  final int id;
  final String lastDigits;
  final int? memberId;
  final String? label;
}

final class Account {
  const Account({
    required this.id,
    required this.name,
    required this.type,
    required this.version,
    this.institution,
    this.holderMemberId,
    this.externalRef,
    this.openingBalance = Money.zero,
    this.openingBalanceDate,
    this.emergencyReserve = false,
    this.closingDay,
    this.dueDay,
    this.creditLimit,
    this.paymentAccountId,
    this.formats = const {},
    this.cards = const [],
    this.active = true,
  });

  factory Account.fromJson(Map<String, dynamic> json) => Account(
    id: json['id'] as int,
    name: json['name'] as String,
    type: AccountType.values.firstWhere((type) => type.wire == json['type']),
    version: json['version'] as int,
    institution: json['institution'] as String?,
    holderMemberId: json['holderMemberId'] as int?,
    externalRef: json['externalRef'] as String?,
    openingBalance: Money.fromApiString(json['openingBalance'] as String),
    openingBalanceDate: json['openingBalanceDate'] as String?,
    emergencyReserve: json['emergencyReserve'] as bool,
    closingDay: json['closingDay'] as int?,
    dueDay: json['dueDay'] as int?,
    creditLimit: switch (json['creditLimit']) {
      final String value => Money.fromApiString(value),
      _ => null,
    },
    paymentAccountId: json['paymentAccountId'] as int?,
    formats: {
      for (final wire in json['importFormats'] as List<dynamic>)
        ImportFormat.values.firstWhere((format) => format.wire == wire),
    },
    cards: [
      for (final card in json['cards'] as List<dynamic>)
        AccountCard.fromJson(card as Map<String, dynamic>),
    ],
    active: json['active'] as bool,
  );

  final int id;
  final String name;
  final AccountType type;

  /// A versão que o PATCH devolve ao backend (AD-17).
  final int version;
  final String? institution;
  final int? holderMemberId;
  final String? externalRef;
  final Money openingBalance;

  /// `yyyy-MM-dd`.
  final String? openingBalanceDate;
  final bool emergencyReserve;
  final int? closingDay;
  final int? dueDay;
  final Money? creditLimit;
  final int? paymentAccountId;
  final Set<ImportFormat> formats;
  final List<AccountCard> cards;
  final bool active;
}

/// Todas, inclusive as desativadas, por nome. É relido a cada visita à tela.
final accountsProvider = FutureProvider.autoDispose<List<Account>>((ref) async {
  final json = await ref.watch(apiClientProvider).get('/api/accounts');
  return [
    for (final item in json! as List<dynamic>)
      Account.fromJson(item as Map<String, dynamic>),
  ];
});

/// Cria a conta, com [id] nulo, ou muda nela o que vier em [body]. Um valor
/// `null` em [body] limpa o campo.
Future<void> saveAccount(
  ProviderContainer container, {
  int? id,
  required Map<String, Object?> body,
}) => runMutation(MutationKey.account, () {
  final api = container.read(apiClientProvider);
  return id == null
      ? api.post('/api/accounts', body: body)
      : api.patch('/api/accounts/$id', body: body);
}, container: container);
