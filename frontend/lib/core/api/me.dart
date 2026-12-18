/// Quem está logado: a resposta de `GET /api/me`. A história que escrever na
/// API acrescenta o `csrfToken`.
final class Me {
  const Me({
    required this.username,
    this.memberName,
    this.permissions = const {},
  });

  factory Me.fromJson(Map<String, dynamic> json) => Me(
    username: json['username'] as String,
    memberName: json['memberName'] as String?,
    permissions: {...(json['permissions'] as List<dynamic>).cast<String>()},
  );

  final String username;
  final String? memberName;

  /// Só elas decidem o que aparece na tela (AD-12).
  final Set<String> permissions;

  String get displayName => memberName ?? username;
}
