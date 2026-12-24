import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

import '../../features/cadastros/cadastros_page.dart';
import '../../features/configuracoes/configuracoes_page.dart';
import '../../features/importar/importar_page.dart';
import '../../features/inicio/inicio_page.dart';
import 'app_route.dart';
import 'app_shell.dart';

GoRouter createRouter({String? initialLocation}) => GoRouter(
  initialLocation: initialLocation,
  // Rota desconhecida vai para o Início.
  onException: (context, state, router) => router.go(AppRoute.inicio.path),
  routes: [
    for (final route in AppRoute.values)
      GoRoute(
        path: route.path,
        pageBuilder: (context, state) => NoTransitionPage<void>(
          // A mesma chave em todas as rotas mantém a casca (menu expandido e
          // foco) ao navegar, sem um Navigator aninhado, que prenderia o Tab
          // dentro do conteúdo.
          key: const ValueKey('shell'),
          child: AppShell(
            route: route,
            loginError: state.uri.queryParameters['login-erro'],
            child: _pageOf(route),
          ),
        ),
      ),
  ],
);

Widget _pageOf(AppRoute route) => switch (route) {
  AppRoute.inicio => const InicioPage(),
  AppRoute.importar => const ImportarPage(),
  AppRoute.cadastros => const CadastrosPage(),
  AppRoute.configuracoes => const ConfiguracoesPage(),
};
