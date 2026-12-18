import 'package:finance_app/core/format/money_formatter.dart';
import 'package:finance_app/core/money/money.dart';
import 'package:flutter_test/flutter_test.dart';

Formatted format(int cents, MoneyDisplay display) =>
    formatMoney(Money.fromCents(cents), display);

void main() {
  test('absoluto mostra e lê só a magnitude', () {
    expect(
      format(-31240, MoneyDisplay.absolute),
      const Formatted('R\$ 312,40', '312 reais e 40 centavos'),
    );
    expect(format(123456, MoneyDisplay.absolute).display, 'R\$ 1.234,56');
    expect(format(5, MoneyDisplay.absolute).display, 'R\$ 0,05');
  });

  test('usa espaço comum depois de R\$', () {
    final display = format(100, MoneyDisplay.absolute).display;
    expect(display.codeUnitAt(2), 0x20);
  });

  test('com sinal usa + e U+2212, e zero não tem sinal', () {
    expect(format(31240, MoneyDisplay.signed).display, '+R\$ 312,40');
    expect(format(-31240, MoneyDisplay.signed).display, '\u2212R\$ 312,40');
    expect(format(0, MoneyDisplay.signed).display, 'R\$ 0,00');
  });

  test('acima, abaixo e igual à média', () {
    expect(
      format(143500, MoneyDisplay.aboveBelow),
      const Formatted('R\$ 1.435,00 acima', '1.435 reais acima'),
    );
    expect(
      format(-1480, MoneyDisplay.aboveBelow),
      const Formatted('R\$ 14,80 abaixo', '14 reais e 80 centavos abaixo'),
    );
    expect(
      format(0, MoneyDisplay.aboveBelow),
      const Formatted('igual à média', 'igual à média'),
    );
  });

  test('leitura por extenso com singular, plural, zero e "menos"', () {
    const readings = {
      -31240: 'menos 312 reais e 40 centavos',
      100: '1 real',
      101: '1 real e 1 centavo',
      40: '40 centavos',
      -1: 'menos 1 centavo',
      0: 'zero reais',
      200: '2 reais',
      184230: '1.842 reais e 30 centavos',
    };
    for (final MapEntry(key: cents, value: spoken) in readings.entries) {
      expect(format(cents, MoneyDisplay.signed).spoken, spoken);
    }
  });

  test('sem valor mostra o traço e lê o motivo', () {
    expect(
      notApplicable('Sem parcela neste mês'),
      const Formatted('–', 'Sem parcela neste mês'),
    );
  });
}
