import '../../core/data/accounts_providers.dart';

/// Como a tela chama cada tipo de conta.
extension AccountTypeLabel on AccountType {
  String get label => switch (this) {
    AccountType.checking => 'Conta corrente',
    AccountType.creditCard => 'Cartão de crédito',
    AccountType.investment => 'Aplicação',
    AccountType.cash => 'Dinheiro vivo',
  };
}

extension ImportFormatLabel on ImportFormat {
  String get label => switch (this) {
    ImportFormat.itauCheckingPdf => 'Extrato Itaú em PDF',
    ImportFormat.itauCheckingOfx => 'Extrato Itaú em OFX',
    ImportFormat.itauCardPdf => 'Fatura Itaú em PDF',
    ImportFormat.c6CardPdf => 'Fatura C6 em PDF',
  };
}
