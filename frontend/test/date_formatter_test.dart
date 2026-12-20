import 'package:finance_app/core/format/date_formatter.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('data da API na tela', () {
    expect(formatDate('2026-12-01'), '01/12/2026');
  });

  test('data digitada: só a que existe', () {
    expect(tryParseDateInput(' 29/02/2028 '), '2028-02-29');
    for (final text in ['29/02/2026', '31/04/2026', '01/13/2026', '1/2/2026']) {
      expect(tryParseDateInput(text), isNull, reason: text);
    }
  });
}
