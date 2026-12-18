import 'package:finance_app/core/money/money.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('API para Money', () {
    test('lê duas casas e ponto', () {
      expect(Money.fromApiString('-1234.56').cents, -123456);
      expect(Money.fromApiString('0.05').cents, 5);
      expect(Money.fromApiString('0.00'), Money.zero);
      expect(Money.fromApiString('-0.00').toApiString(), '0.00');
    });

    // Só falha na web (`--platform chrome`): na VM `int` não tem `-0`.
    test('zero negativo ordena como zero', () {
      expect(Money.fromApiString('-0.00').compareTo(Money.zero), 0);
      expect(Money.parseInput('-0').compareTo(Money.zero), 0);
      expect((-Money.zero).compareTo(Money.zero), 0);
    });

    for (final invalid in [
      '1234,56',
      '1.5',
      'abc',
      '',
      '1',
      '1.234',
      '1,234.56',
      '+1.00',
      ' 1.00',
      '1.00\n',
      '.50',
      '10000000000000.00',
    ]) {
      test('recusa "$invalid"', () {
        expect(() => Money.fromApiString(invalid), throwsFormatException);
      });
    }

    test('aceita o maior DECIMAL(15,2) sem perder centavos', () {
      const largest = '9999999999999.99';
      expect(Money.fromApiString(largest).toApiString(), largest);
    });

    test('volta para a mesma string', () {
      for (final value in ['-1234.56', '0.05', '-0.05', '0.00', '100.10']) {
        expect(Money.fromApiString(value).toApiString(), value);
      }
    });
  });

  group('texto digitado', () {
    const valid = {
      '1.234,56': 123456,
      '1234': 123400,
      '12,5': 1250,
      '-0,99': -99,
      '1.234.567,89': 123456789,
      ' 7,00 ': 700,
      '0': 0,
    };
    for (final MapEntry(key: text, value: cents) in valid.entries) {
      test('lê "$text"', () {
        expect(Money.tryParseInput(text), Money.fromCents(cents));
        expect(Money.parseInput(text), Money.fromCents(cents));
      });
    }

    for (final invalid in [
      '1.23',
      '1,234',
      '1,2,3',
      '',
      r'R$',
      '-',
      '12,',
      ',5',
      '12.34,00',
      '0.500',
      '1 234',
      '--1',
      '10.000.000.000.000',
    ]) {
      test('recusa "$invalid"', () {
        expect(Money.tryParseInput(invalid), isNull);
        expect(() => Money.parseInput(invalid), throwsFormatException);
      });
    }
  });

  group('contas e ordem', () {
    const a = Money.fromCents(1010);
    const b = Money.fromCents(-20);

    test('soma, subtrai, nega e tira o absoluto', () {
      expect(a + b, const Money.fromCents(990));
      expect(a - b, const Money.fromCents(1030));
      expect(-a, const Money.fromCents(-1010));
      expect(b.abs(), const Money.fromCents(20));
      expect(-Money.zero, Money.zero);
    });

    test('soma que erraria em double é exata', () {
      expect(
        Money.fromApiString('0.10') + Money.fromApiString('0.20'),
        Money.fromApiString('0.30'),
      );
    });

    test('compara por centavos', () {
      expect(a, Money.fromApiString('10.10'));
      expect(a.hashCode, Money.fromApiString('10.10').hashCode);
      expect(a, isNot(b));
      expect(b < a, isTrue);
      expect(b <= a, isTrue);
      expect(a > b, isTrue);
      expect(a >= a, isTrue);
      expect(a <= a, isTrue);
      expect(a < a, isFalse);
      expect(a > a, isFalse);
      expect([a, Money.zero, b]..sort(), [b, Money.zero, a]);
    });
  });
}
