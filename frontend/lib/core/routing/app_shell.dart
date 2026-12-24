import 'package:flutter/semantics.dart' show SemanticsRole;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../shared/access_denied.dart';
import '../../shared/api_error.dart';
import '../../shared/entry_failure.dart';
import '../../shared/navigation_rail.dart';
import '../../shared/page_header.dart';
import '../../shared/session_warning.dart';
import '../api/api_client.dart';
import '../api/me.dart';
import '../data/accounts_providers.dart';
import '../data/me_providers.dart';
import '../session/login_error.dart';
import '../theme/tokens.dart';
import 'app_route.dart';

/// Os grupos do menu, separados por divisor. Só entra tela que existe.
const _menu = [
  [
    (route: AppRoute.inicio, icon: Icons.home_outlined),
    (route: AppRoute.importar, icon: Icons.upload_file_outlined),
  ],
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

  /// O motivo em `?login-erro=`: a sessão não existe e nada é perguntado à API.
  final String? loginError;
  final Widget child;

  @override
  ConsumerState<AppShell> createState() => _AppShellState();
}

class _AppShellState extends ConsumerState<AppShell> {
  bool _expanded = false;
  bool _signingOut = false;

  /// Cada visita a uma tela relê as contas. Na troca, a tela nova as observa no
  /// mesmo quadro em que a velha sai, e o `autoDispose` não chega a descartar.
  /// Se ninguém as observava, a tela nova já as pede, e não há o que invalidar.
  @override
  void didUpdateWidget(AppShell oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.route == widget.route || !ref.read(accountsProvider.exists)) {
      return;
    }
    // Durante o build o Riverpod não deixa invalidar.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.invalidate(accountsProvider);
    });
  }

  /// De volta do login, leva à tela em que a sessão expirou (AD-13).
  void _restoreRoute() {
    final saved = ref.read(apiClientProvider).takeSavedRoute();
    if (AppRoute.values.any((route) => route.path == saved)) context.go(saved!);
  }

  Future<void> _signOut() async {
    if (_signingOut) return;
    _signingOut = true;
    try {
      await ref.read(apiClientProvider).logout();
    } catch (error) {
      _signingOut = false;
      if (mounted) showApiError(context, error);
    }
  }

  @override
  Widget build(BuildContext context) {
    final loginError = widget.loginError;
    if (loginError != null) return _entryFailure(loginError);

    ref.listen(meProvider, (previous, next) {
      if (next is AsyncData) _restoreRoute();
    });

    // Uma releitura que falha, depois de gravar um cadastro, mantém a tela com
    // o que já se sabia.
    return switch (ref.watch(meProvider)) {
      AsyncValue(:final value?) => _frame(value),
      // No 401 a página já está saindo para o login.
      AsyncError(error: Unauthenticated()) || AsyncLoading() => Scaffold(
        body: Center(
          child: Semantics(liveRegion: true, child: const Text('Carregando…')),
        ),
      ),
      AsyncError() => _entryFailure(loginFailedReason),
    };
  }

  Widget _entryFailure(String reason) => EntryFailure(
    message: loginErrorMessage(reason),
    onLogin: () => ref.read(apiClientProvider).goToLogin(),
  );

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
      child: SessionWarning(child: _shell(me, groups)),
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
                onSignOut: _signOut,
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
