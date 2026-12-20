/// Datas de negócio: `yyyy-MM-dd` na API e `dd/mm/aaaa` na tela (AD-6 e AD-14).
library;

import 'package:intl/intl.dart';

final _api = DateFormat('yyyy-MM-dd');
final _display = RegExp(r'^(\d{2})/(\d{2})/(\d{4})$');

/// `2026-12-01` como `01/12/2026`.
String formatDate(String apiDate) {
  final date = _api.parseStrict(apiDate);
  String two(int value) => value.toString().padLeft(2, '0');
  return '${two(date.day)}/${two(date.month)}/${date.year}';
}

/// O texto digitado como data da API, ou `null` quando não é uma data que
/// existe.
String? tryParseDateInput(String text) {
  final match = _display.firstMatch(text.trim());
  if (match == null) return null;
  final day = int.parse(match[1]!);
  final month = int.parse(match[2]!);
  final year = int.parse(match[3]!);
  // O construtor empurra 31/02 para março: só vale o que volta igual.
  final date = DateTime.utc(year, month, day);
  if (date.day != day || date.month != month || date.year != year) return null;
  return '${match[3]}-${match[2]}-${match[1]}';
}
