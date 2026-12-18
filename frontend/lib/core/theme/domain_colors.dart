import 'package:material_ui/material_ui.dart';

import 'tokens.dart';

/// Papéis de domínio, que o `ColorScheme` do M3 não tem (AD-14). Leia com
/// `Theme.of(context).extension<DomainColors>()!`.
@immutable
class DomainColors extends ThemeExtension<DomainColors> {
  const DomainColors({
    required this.positive,
    required this.warning,
    required this.warningContainer,
    required this.onWarningContainer,
    required this.expense,
    required this.income,
  });

  DomainColors.fromPalette(AncoraPalette palette)
    : this(
        positive: palette.positive,
        warning: palette.warning,
        warningContainer: palette.warningContainer,
        onWarningContainer: palette.onWarningContainer,
        expense: palette.expense,
        income: palette.income,
      );

  final Color positive;
  final Color warning;
  final Color warningContainer;
  final Color onWarningContainer;
  final Color expense;
  final Color income;

  @override
  DomainColors copyWith({
    Color? positive,
    Color? warning,
    Color? warningContainer,
    Color? onWarningContainer,
    Color? expense,
    Color? income,
  }) => DomainColors(
    positive: positive ?? this.positive,
    warning: warning ?? this.warning,
    warningContainer: warningContainer ?? this.warningContainer,
    onWarningContainer: onWarningContainer ?? this.onWarningContainer,
    expense: expense ?? this.expense,
    income: income ?? this.income,
  );

  @override
  DomainColors lerp(DomainColors? other, double t) {
    if (other == null) return this;
    return DomainColors(
      positive: Color.lerp(positive, other.positive, t)!,
      warning: Color.lerp(warning, other.warning, t)!,
      warningContainer: Color.lerp(
        warningContainer,
        other.warningContainer,
        t,
      )!,
      onWarningContainer: Color.lerp(
        onWarningContainer,
        other.onWarningContainer,
        t,
      )!,
      expense: Color.lerp(expense, other.expense, t)!,
      income: Color.lerp(income, other.income, t)!,
    );
  }
}
