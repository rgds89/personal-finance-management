import 'dart:io';

import 'package:finance_app/core/theme/app_theme.dart';
import 'package:finance_app/core/theme/domain_colors.dart';
import 'package:finance_app/core/theme/typography.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  test('tokens Âncora por cima do ColorScheme, em claro e escuro', () {
    final light = buildTheme(Brightness.light);
    final dark = buildTheme(Brightness.dark);

    expect(light.colorScheme.primary, const Color(0xFF1B3A63));
    expect(light.colorScheme.tertiary, const Color(0xFF8A4512));
    expect(light.colorScheme.surface, const Color(0xFFF8F9FC));
    expect(dark.colorScheme.primary, const Color(0xFFA9C7F2));
    expect(dark.colorScheme.tertiary, const Color(0xFFF2B27A));
    expect(dark.colorScheme.surface, const Color(0xFF10131A));
    expect(light.extension<DomainColors>()!.expense, const Color(0xFF3B4350));
    expect(dark.extension<DomainColors>()!.income, const Color(0xFFB5CDEE));
    expect(light.textTheme.labelSmall!.fontFamily, appFontFamily);
    expect(light.textTheme.bodyMedium!.fontFamilyFallback, appFontFallback);
  });

  test('antes do app, o index.html pinta o fundo dos dois temas', () {
    final html = File('web/index.html').readAsStringSync();

    for (final brightness in Brightness.values) {
      final surface = buildTheme(brightness).colorScheme.surface;
      final hex = surface.toARGB32().toRadixString(16).substring(2);
      expect(html, contains('background: #${hex.toUpperCase()}'));
    }
  });

  test('todo estilo de valor usa figuras tabulares', () {
    for (final style in const [
      AppTypography.displayFolego,
      AppTypography.displayFolegoCurrency,
      AppTypography.valueStat,
      AppTypography.valueSummary,
      AppTypography.valueReserva,
      AppTypography.valueRow,
    ]) {
      expect(style.fontFeatures, contains(const FontFeature.tabularFigures()));
    }
  });
}
