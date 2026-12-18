import 'package:flutter/semantics.dart' show SemanticsRole;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../shared/access_denied.dart';
import '../../shared/entry_failure.dart';
import '../../shared/navigation_rail.dart';
import '../../shared/page_header.dart';
import '../api/api_client.dart';
import '../api/me.dart';
import '../data/me_providers.dart';
import '../theme/tokens.dart';
import 'app_route.dart';

/// Os grupos do menu, separados por divisor. Só entra tela que existe.
const _menu = [
  [(route: AppRoute.inicio, icon: Icons.home_outlined)],
  [(route: AppRoute.cadastros, icon: Icons.folder_outlined)],
];

/// A casca: espera a sessão, monta o menu pelas permissões e barra a rota que
/// elas não abrem.
class AppShell extends ConsumerStatefulWidget {
  const AppShell({
    super.key,
    required this.route,
    required this.loginError,
    required this.child,
  });

  final AppRoute route;

  /// Veio `?login-erro=`: a sessão não existe e nada é perguntado à API.
  final bool loginError;
  final Widget child;

  @override
  ConsumerState<AppShell> createState() => _AppShellState();
}

class _AppShellState extends ConsumerState<AppShell> {
  bool _expanded = false;

  @override
  Widget build(BuildContext context) {
    if (widget.loginError) return _entryFailure();

    return switch (ref.watch(meProvider)) {
      AsyncData(:final value) => _frame(value),
      // No 401 a página já está saindo para o login.
      AsyncError(error: Unauthenticated()) || AsyncLoading() => Scaffold(
        body: Center(
          child: Semantics(liveRegion: true, child: const Text('Carregando…')),
        ),
      ),
      AsyncError() => _entryFailure(),
    };
  }

  Widget _entryFailure() =>
      EntryFailure(onLogin: () => ref.read(apiClientProvider).goToLogin());

  Widget _frame(Me me) {
    final groups = [
      for (final group in _menu)
        [
          for (final (:route, :icon) in group)
            if (route.allows(me.permissions))
              RailDestination(
                label: route.title,
                icon: icon,
                selected: route == widget.route,
                onTap: () => context.go(route.path),
              ),
        ],
    ];

    // No navegador é o título da aba e do histórico (WCAG 2.4.2).
    return Title(
      title: '${widget.route.title} · $appTitle',
      color: Theme.of(context).colorScheme.primary,
      child: _shell(me, groups),
    );
  }

  Widget _shell(Me me, List<List<RailDestination>> groups) {
    return Scaffold(
      body: Row(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          // Cada lado é um grupo: o Tab percorre o menu inteiro e depois a tela.
          // E é uma região, que o leitor de tela alcança sem passar pelo outro.
          Semantics(
            role: SemanticsRole.navigation,
            container: true,
            explicitChildNodes: true,
            child: FocusTraversalGroup(
              child: AppNavigationRail(
                expanded: _expanded,
                onToggle: () => setState(() => _expanded = !_expanded),
                groups: groups,
              ),
            ),
          ),
          Expanded(
            child: Semantics(
              role: SemanticsRole.main,
              container: true,
              explicitChildNodes: true,
              child: FocusTraversalGroup(
                child: Padding(
                  padding: AppSizes.pagePadding,
                  child: widget.route.allows(me.permissions)
                      ? widget.child
                      : Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            const PageHeader(),
                            Expanded(
                              child: AccessDenied(
                                onHome: () => context.go(AppRoute.inicio.path),
                              ),
                            ),
                          ],
                        ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
