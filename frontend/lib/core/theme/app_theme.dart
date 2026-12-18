/// O único `ThemeData` do app, em claro e escuro (AD-14).
library;

import 'package:material_ui/material_ui.dart';

import 'domain_colors.dart';
import 'tokens.dart';
import 'typography.dart';

ThemeData buildTheme(Brightness brightness) {
  final palette = brightness == Brightness.dark
      ? AncoraPalette.dark
      : AncoraPalette.light;
  final scheme =
      ColorScheme.fromSeed(
        seedColor: seedColor,
        brightness: brightness,
      ).copyWith(
        primary: palette.primary,
        onPrimary: palette.onPrimary,
        primaryContainer: palette.primaryContainer,
        onPrimaryContainer: palette.onPrimaryContainer,
        secondary: palette.secondary,
        secondaryContainer: palette.secondaryContainer,
        onSecondaryContainer: palette.onSecondaryContainer,
        tertiary: palette.tertiary,
        surface: palette.surface,
        surfaceContainer: palette.surfaceContainer,
        surfaceContainerHigh: palette.surfaceContainerHigh,
        onSurface: palette.onSurface,
        onSurfaceVariant: palette.onSurfaceVariant,
        outline: palette.outline,
        outlineVariant: palette.outlineVariant,
        error: palette.error,
        onError: palette.onError,
        errorContainer: palette.errorContainer,
        onErrorContainer: palette.onErrorContainer,
        // A elevação vem do tom da superfície, nunca de um matiz da marca.
        surfaceTint: Colors.transparent,
      );

  const rounded = RoundedRectangleBorder(
    borderRadius: BorderRadius.all(Radius.circular(AppRadius.md)),
  );
  // Sem a folga de toque, o anel de foco contorna o botão que se vê.
  const button = ButtonStyle(
    shape: WidgetStatePropertyAll(rounded),
    textStyle: WidgetStatePropertyAll(AppTypography.labelButton),
    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
  );
  OutlineInputBorder fieldBorder(Color color, [double width = 1]) =>
      OutlineInputBorder(
        borderRadius: const BorderRadius.all(Radius.circular(AppRadius.md)),
        borderSide: BorderSide(color: color, width: width),
      );

  return ThemeData(
    colorScheme: scheme,
    scaffoldBackgroundColor: palette.surface,
    fontFamily: appFontFamily,
    fontFamilyFallback: appFontFallback,
    textTheme: const TextTheme(
      headlineSmall: AppTypography.titlePage,
      titleMedium: AppTypography.titleCard,
      bodyLarge: AppTypography.bodyLg,
      bodyMedium: AppTypography.body,
      bodySmall: AppTypography.caption,
      labelLarge: AppTypography.labelButton,
    ),
    filledButtonTheme: const FilledButtonThemeData(style: button),
    outlinedButtonTheme: const OutlinedButtonThemeData(style: button),
    textButtonTheme: const TextButtonThemeData(style: button),
    cardTheme: CardThemeData(
      color: palette.surfaceContainer,
      elevation: 1,
      shape: rounded,
    ),
    dialogTheme: DialogThemeData(
      backgroundColor: palette.surfaceContainerHigh,
      barrierColor: Colors.black.withValues(alpha: 0.32),
      shape: rounded,
    ),
    snackBarTheme: const SnackBarThemeData(
      behavior: SnackBarBehavior.floating,
      shape: rounded,
    ),
    inputDecorationTheme: InputDecorationThemeData(
      border: fieldBorder(palette.outline),
      enabledBorder: fieldBorder(palette.outline),
      focusedBorder: fieldBorder(palette.tertiary, AppFocus.fieldBorderWidth),
    ),
    dividerTheme: DividerThemeData(color: palette.outlineVariant),
    extensions: [DomainColors.fromPalette(palette)],
  );
}
