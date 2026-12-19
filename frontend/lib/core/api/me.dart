/// Quem está logado: a resposta de `GET /api/me`.
final class Me {
  const Me({
    required this.username,
    this.memberName,
    this.permissions = const {},
    this.csrfToken,
  });

  factory Me.fromJson(Map<String, dynamic> json) => Me(
    username: json['username'] as String,
    memberName: json['memberName'] as String?,
    permissions: {...(json['permissions'] as List<dynamic>).cast<String>()},
    csrfToken: json['csrfToken'] as String?,
  );

  final String username;
  final String? memberName;

  /// Só elas decidem o que aparece na tela (AD-12).
  final Set<String> permissions;

  /// Vai no `X-XSRF-TOKEN` das escritas (AD-9 de segurança).
  final String? csrfToken;

  String get displayName => memberName ?? username;
}
