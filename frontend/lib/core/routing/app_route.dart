/// O nome do app, no título do documento.
const appTitle = 'Controle Financeiro';

/// As rotas e a regra de permissão de cada uma, usada pela tela e pelo menu
/// (AD-12).
enum AppRoute {
  inicio(path: '/', title: 'Início'),
  importar(path: '/importar', title: 'Importar', anyOf: {'import:write'}),
  cadastros(
    path: '/cadastros',
    title: 'Cadastros',
    anyOf: {
      'account:write',
      'member:write',
      'category:write',
      'counterparty:write',
      'debt:write',
    },
  ),
  configuracoes(
    path: '/configuracoes',
    title: 'Configurações',
    anyOf: {'settings:write'},
  );

  const AppRoute({
    required this.path,
    required this.title,
    this.anyOf = const {},
  });

  final String path;
  final String title;

  /// Basta uma destas; vazio libera todos.
  final Set<String> anyOf;

  /// Esconder é conveniência; a barreira é o `@PreAuthorize` do backend.
  bool allows(Set<String> permissions) =>
      anyOf.isEmpty || anyOf.any(permissions.contains);
}
