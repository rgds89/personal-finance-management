import 'package:flutter/semantics.dart';
import 'package:flutter_web_plugins/url_strategy.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'core/app_provider_scope.dart';
import 'core/routing/app_route.dart';
import 'core/routing/app_router.dart';
import 'core/theme/app_theme.dart';

void main() {
  usePathUrlStrategy();
  WidgetsFlutterBinding.ensureInitialized();
  // No web a árvore de semântica só existe se for pedida (AD-14).
  SemanticsBinding.instance.ensureSemantics();
  runApp(const AppProviderScope(child: FinanceApp()));
}

class FinanceApp extends StatefulWidget {
  const FinanceApp({super.key, this.initialLocation});

  /// Só os testes passam; no navegador vale a URL da página.
  final String? initialLocation;

  @override
  State<FinanceApp> createState() => _FinanceAppState();
}

class _FinanceAppState extends State<FinanceApp> {
  late final GoRouter _router = createRouter(
    initialLocation: widget.initialLocation,
  );

  @override
  void dispose() {
    _router.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => MaterialApp.router(
    title: appTitle,
    theme: buildTheme(Brightness.light),
    darkTheme: buildTheme(Brightness.dark),
    themeMode: ThemeMode.system,
    // A troca de tema não é uma das transições do produto.
    themeAnimationStyle: AnimationStyle.noAnimation,
    locale: const Locale('pt', 'BR'),
    supportedLocales: const [Locale('pt', 'BR')],
    localizationsDelegates: GlobalMaterialLocalizations.delegates,
    routerConfig: _router,
  );
}
