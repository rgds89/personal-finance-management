/// Formatador único de valores (AD-12).
library;

import 'package:intl/intl.dart';

import '../money/money.dart';

enum MoneyDisplay {
  /// Gasto e receita: só a magnitude.
  absolute,

  /// Fôlego e ajuste: `+` ou `−` (U+2212); zero sem sinal.
  signed,

  /// Diferença: "acima", "abaixo" ou "igual à média".
  aboveBelow,
}

/// Texto de tela e o que o leitor de tela lê no lugar dele.
final class Formatted {
  const Formatted(this.display, this.spoken);

  final String display;
  final String spoken;

  @override
  bool operator ==(Object other) =>
      other is Formatted && other.display == display && other.spoken == spoken;

  @override
  int get hashCode => Object.hash(display, spoken);

  @override
  String toString() => 'Formatted($display, $spoken)';
}

const _locale = 'pt_BR';
const _minusSign = '\u2212';

final _wholeFormat = NumberFormat.decimalPattern(_locale);

Formatted formatMoney(Money value, MoneyDisplay display) {
  final amount = _amount(value);
  final spoken = _spoken(value);
  final negativeSpoken = value.isNegative ? 'menos $spoken' : spoken;

  switch (display) {
    case MoneyDisplay.absolute:
      return Formatted(amount, spoken);
    case MoneyDisplay.signed:
      final sign = value.isZero ? '' : (value.isNegative ? _minusSign : '+');
      return Formatted('$sign$amount', negativeSpoken);
    case MoneyDisplay.aboveBelow:
      if (value.isZero) {
        return const Formatted('igual à média', 'igual à média');
      }
      final direction = value.isNegative ? 'abaixo' : 'acima';
      return Formatted('$amount $direction', '$spoken $direction');
  }
}

/// O "–" de "não se aplica", lido como o motivo.
Formatted notApplicable(String reason) => Formatted('–', reason);

/// Magnitude como `R$ 1.234,56`, com espaço comum.
String _amount(Money value) {
  final cents = value.cents.abs();
  final fraction = (cents % 100).toString().padLeft(2, '0');
  return 'R\$ ${_wholeFormat.format(cents ~/ 100)},$fraction';
}

/// Magnitude por extenso; o sinal fica com quem chama.
String _spoken(Money value) {
  final total = value.cents.abs();
  if (total == 0) return 'zero reais';

  final reais = total ~/ 100;
  final centavos = total % 100;
  return [
    if (reais > 0)
      Intl.plural(
        reais,
        one: '${_wholeFormat.format(reais)} real',
        other: '${_wholeFormat.format(reais)} reais',
        locale: _locale,
      ),
    if (centavos > 0)
      Intl.plural(
        centavos,
        one: '$centavos centavo',
        other: '$centavos centavos',
        locale: _locale,
      ),
  ].join(' e ');
}
