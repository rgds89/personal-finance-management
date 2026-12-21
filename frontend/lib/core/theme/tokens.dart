/// Tokens do DESIGN.md: paleta Âncora, raios, medidas e durações. Nenhum widget
/// define cor, fonte, raio ou duração fora de `core/theme/` (AD-14).
library;

import 'package:flutter/widgets.dart';

/// Semente do `ColorScheme.fromSeed`, que gera os papéis M3 não fixados.
const seedColor = Color(0xFF1B3A63);

/// Os tokens de cor de um tema da paleta Âncora.
final class AncoraPalette {
  const AncoraPalette({
    required this.primary,
    required this.onPrimary,
    required this.primaryContainer,
    required this.onPrimaryContainer,
    required this.secondary,
    required this.secondaryContainer,
    required this.onSecondaryContainer,
    required this.tertiary,
    required this.surface,
    required this.surfaceContainer,
    required this.surfaceContainerHigh,
    required this.onSurface,
    required this.onSurfaceVariant,
    required this.outline,
    required this.outlineVariant,
    required this.error,
    required this.onError,
    required this.errorContainer,
    required this.onErrorContainer,
    required this.positive,
    required this.warning,
    required this.warningContainer,
    required this.onWarningContainer,
    required this.expense,
    required this.income,
  });

  static const light = AncoraPalette(
    primary: Color(0xFF1B3A63),
    onPrimary: Color(0xFFFFFFFF),
    primaryContainer: Color(0xFFD6E3FA),
    onPrimaryContainer: Color(0xFF0B1F3A),
    secondary: Color(0xFF4F5B6E),
    secondaryContainer: Color(0xFFD8E3F8),
    onSecondaryContainer: Color(0xFF111C2B),
    tertiary: Color(0xFF8A4512),
    surface: Color(0xFFF8F9FC),
    surfaceContainer: Color(0xFFECEEF3),
    surfaceContainerHigh: Color(0xFFE2E5EB),
    onSurface: Color(0xFF191C21),
    onSurfaceVariant: Color(0xFF43474E),
    outline: Color(0xFF73777F),
    outlineVariant: Color(0xFFC3C6CF),
    error: Color(0xFFB3261E),
    onError: Color(0xFFFFFFFF),
    errorContainer: Color(0xFFF9DEDC),
    onErrorContainer: Color(0xFF410E0B),
    positive: Color(0xFF24643F),
    warning: Color(0xFF7E4D00),
    warningContainer: Color(0xFFFFDDB6),
    onWarningContainer: Color(0xFF2C1700),
    expense: Color(0xFF3B4350),
    income: Color(0xFF244E7A),
  );

  static const dark = AncoraPalette(
    primary: Color(0xFFA9C7F2),
    onPrimary: Color(0xFF0B2A4F),
    primaryContainer: Color(0xFF203D63),
    onPrimaryContainer: Color(0xFFD6E3FA),
    secondary: Color(0xFFBCC7DB),
    secondaryContainer: Color(0xFF3C4758),
    onSecondaryContainer: Color(0xFFD8E3F8),
    tertiary: Color(0xFFF2B27A),
    surface: Color(0xFF10131A),
    surfaceContainer: Color(0xFF1C2027),
    surfaceContainerHigh: Color(0xFF262A32),
    onSurface: Color(0xFFE1E2E9),
    onSurfaceVariant: Color(0xFFC3C6CF),
    outline: Color(0xFF8D9199),
    outlineVariant: Color(0xFF43474E),
    error: Color(0xFFFFB4AB),
    onError: Color(0xFF690005),
    errorContainer: Color(0xFF93000A),
    onErrorContainer: Color(0xFFFFDAD6),
    positive: Color(0xFF8FD3A6),
    warning: Color(0xFFF7BD70),
    warningContainer: Color(0xFF623A00),
    onWarningContainer: Color(0xFFFFDDB6),
    expense: Color(0xFFC4C9D4),
    income: Color(0xFFB5CDEE),
  );

  final Color primary;
  final Color onPrimary;
  final Color primaryContainer;
  final Color onPrimaryContainer;
  final Color secondary;
  final Color secondaryContainer;
  final Color onSecondaryContainer;
  final Color tertiary;
  final Color surface;
  final Color surfaceContainer;
  final Color surfaceContainerHigh;
  final Color onSurface;
  final Color onSurfaceVariant;
  final Color outline;
  final Color outlineVariant;
  final Color error;
  final Color onError;
  final Color errorContainer;
  final Color onErrorContainer;
  final Color positive;
  final Color warning;
  final Color warningContainer;
  final Color onWarningContainer;
  final Color expense;
  final Color income;
}

abstract final class AppRadius {
  static const double sm = 3;
  static const double md = 6;

  /// Só para formas redondas.
  static const double full = 9999;
}

abstract final class AppSizes {
  static const pagePadding = EdgeInsets.fromLTRB(28, 20, 28, 24);
  static const double gap = 16;
  static const double gapSmall = 8;
  static const double headerHeight = 44;
  static const double avatar = 30;
  static const double railCollapsed = 80;
  static const double railExpanded = 360;
  static const double railPadding = 12;
  static const double railPaddingVertical = 14;

  /// Item do menu: 56 de largura recolhido, 56 de altura expandido.
  static const double railItem = 56;
  static const double railItemCollapsedHeight = 48;
  static const double railIndicatorHeight = 32;

  /// Diálogo de formulário e a altura dos campos dele.
  static const double dialogMinWidth = 320;
  static const double dialogMaxWidth = 420;
  static const double dialogFieldHeight = 48;

  /// A coluna da esquerda da grade do Início, a do hero.
  static const double heroColumn = 390;

  /// O `empty-hero` do Início vazio e o espaço entre o título e a mensagem.
  static const emptyHeroPadding = EdgeInsets.symmetric(
    horizontal: 32,
    vertical: 30,
  );
  static const double emptyHeroGap = 6;

  /// Sombra do hero, um pouco mais marcada que a do card.
  static const double heroElevation = 3;

  /// O `step-card`, o círculo do número e a seta entre os passos.
  static const double stepCardPadding = 20;
  static const double stepCardGap = 10;
  static const double stepNumber = 30;
  static const double stepNumberIcon = 18;
  static const double stepArrow = 24;
  static const double stepArrowGap = 14;

  /// Abaixo desta largura de tela útil, os passos não cabem lado a lado.
  static const double stepsRowMinWidth = 390;

  /// Contorno tracejado: espessura, traço e intervalo.
  static const double outlineWidth = 1;
  static const double dash = 4;
  static const double dashGap = 4;
}

abstract final class AppFocus {
  static const double width = 3;
  static const double offset = 2;
  static const double fieldBorderWidth = 2;
}

/// Durações de movimento. Passe por `motionDuration` antes de usar.
abstract final class AppDurations {
  static const cardEntry = Duration(milliseconds: 200);
  static const cardStagger = Duration(milliseconds: 40);
  static const rail = Duration(milliseconds: 200);
}
