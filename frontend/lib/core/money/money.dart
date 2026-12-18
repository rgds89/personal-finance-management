/// Dinheiro em centavos inteiros (AD-6 e AD-12). Nenhum caminho passa por
/// `double`, nem no parse.
final class Money implements Comparable<Money> {
  const Money.fromCents(this.cents);

  /// String decimal da API: duas casas e ponto (`"-1234.56"`).
  factory Money.fromApiString(String value) {
    final match = _apiFormat.firstMatch(value);
    final money = match == null
        ? null
        : _fromParts(match[1]!, match[2]!, match[3]!);
    if (money == null) {
      throw FormatException('Valor inválido vindo da API', value);
    }
    return money;
  }

  /// Texto digitado (`"1.234,56"`, `"1234"`, `"12,5"`, `"-0,99"`).
  factory Money.parseInput(String text) {
    final money = tryParseInput(text);
    if (money == null) {
      throw FormatException('Valor inválido', text);
    }
    return money;
  }

  /// Como [Money.parseInput], mas devolve `null` quando o texto não é um valor.
  static Money? tryParseInput(String text) {
    final match = _inputFormat.firstMatch(text.trim());
    if (match == null) return null;
    return _fromParts(
      match[1]!,
      match[2]!.replaceAll('.', ''),
      (match[3] ?? '').padRight(2, '0'),
    );
  }

  static const zero = Money.fromCents(0);

  static final _apiFormat = RegExp(r'^(-?)(\d+)\.(\d{2})$');

  // O ponto só vale como separador de milhar, em grupos de três.
  static final _inputFormat = RegExp(
    r'^(-?)([1-9]\d{0,2}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?$',
  );

  // DECIMAL(15,2) no banco. O limite também mantém os centavos abaixo de 2^53,
  // o maior inteiro exato na web.
  static const _maxWholeDigits = 13;

  static Money? _fromParts(String sign, String whole, String fraction) {
    if (whole.length > _maxWholeDigits) return null;
    final cents = int.parse(whole) * 100 + int.parse(fraction);
    // `0 - x` em vez de `-x`: na web, `-0` é um zero negativo.
    return Money.fromCents(sign == '-' ? 0 - cents : cents);
  }

  final int cents;

  bool get isNegative => cents < 0;

  bool get isZero => cents == 0;

  String toApiString() {
    final magnitude = cents.abs();
    final fraction = (magnitude % 100).toString().padLeft(2, '0');
    return '${isNegative ? '-' : ''}${magnitude ~/ 100}.$fraction';
  }

  Money operator +(Money other) => Money.fromCents(cents + other.cents);

  Money operator -(Money other) => Money.fromCents(cents - other.cents);

  Money operator -() => Money.fromCents(0 - cents);

  Money abs() => Money.fromCents(cents.abs());

  bool operator <(Money other) => cents < other.cents;

  bool operator <=(Money other) => cents <= other.cents;

  bool operator >(Money other) => cents > other.cents;

  bool operator >=(Money other) => cents >= other.cents;

  @override
  int compareTo(Money other) => cents.compareTo(other.cents);

  @override
  bool operator ==(Object other) => other is Money && other.cents == cents;

  @override
  int get hashCode => cents.hashCode;

  @override
  String toString() => 'Money(${toApiString()})';
}
