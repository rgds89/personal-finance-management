/// Rampa tipográfica do DESIGN.md. As cores vêm do tema de quem usa.
library;

import 'package:flutter/widgets.dart';

/// A Roboto Flex, registrada no `pubspec.yaml` com este nome.
const appFontFamily = 'Roboto';

/// Glifos da UX que a Roboto Flex não tem (✓ ○ ▾).
const appFontFallback = ['Noto Sans Symbols 2'];

/// Figuras tabulares, obrigatórias em todo valor monetário.
const _tabular = [FontFeature.tabularFigures()];

abstract final class AppTypography {
  static const displayFolego = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 64,
    fontWeight: FontWeight.w500,
    height: 1.1,
    letterSpacing: -1.28,
    fontFeatures: _tabular,
  );
  static const displayFolegoCurrency = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 28,
    fontWeight: FontWeight.w500,
    fontFeatures: _tabular,
  );
  static const headlineVazio = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 30,
    fontWeight: FontWeight.w500,
  );
  static const valueStat = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 26,
    fontWeight: FontWeight.w500,
    letterSpacing: -0.26,
    fontFeatures: _tabular,
  );
  static const titlePage = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 24,
    fontWeight: FontWeight.w500,
  );
  static const valueSummary = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 22,
    fontWeight: FontWeight.w500,
    fontFeatures: _tabular,
  );
  static const titleStep = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 18,
    fontWeight: FontWeight.w500,
  );
  static const valueReserva = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 18,
    fontWeight: FontWeight.w700,
    fontFeatures: _tabular,
  );
  static const valueRow = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 17,
    fontWeight: FontWeight.w500,
    fontFeatures: _tabular,
  );
  static const titleCard = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 16,
    fontWeight: FontWeight.w500,
  );
  static const titleAlert = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 15,
    fontWeight: FontWeight.w700,
  );
  static const bodyStrong = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 15,
    fontWeight: FontWeight.w500,
  );
  static const bodyLg = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 15,
    fontWeight: FontWeight.w400,
    height: 1.4,
  );
  static const body = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 14,
    fontWeight: FontWeight.w400,
    height: 1.4,
  );
  static const labelButton = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 14,
    fontWeight: FontWeight.w600,
    height: 1.2,
  );
  static const meta = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 13,
    fontWeight: FontWeight.w400,
    height: 1.4,
  );
  static const caption = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 12,
    fontWeight: FontWeight.w400,
  );
  static const labelBadge = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 12,
    fontWeight: FontWeight.w600,
    height: 1.4,
  );
  static const labelTag = TextStyle(
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    fontSize: 11,
    fontWeight: FontWeight.w700,
  );
}
