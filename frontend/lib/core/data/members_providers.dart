/// Os membros da família: `GET /api/members` e as gravações do recurso.
library;

import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'api_client_provider.dart';
import 'invalidation.dart';

/// Uma pessoa ou a casa, com o nome que a API usa.
enum MemberType {
  person('PERSON'),
  household('HOUSEHOLD');

  const MemberType(this.wire);

  final String wire;
}

final class Member {
  const Member({
    required this.id,
    required this.name,
    required this.type,
    this.sortOrder,
    this.active = true,
    this.login,
  });

  factory Member.fromJson(Map<String, dynamic> json) => Member(
    id: json['id'] as int,
    name: json['name'] as String,
    type: MemberType.values.firstWhere((type) => type.wire == json['type']),
    sortOrder: json['sortOrder'] as int?,
    active: json['active'] as bool,
    login: json['login'] as String?,
  );

  final int id;
  final String name;
  final MemberType type;
  final int? sortOrder;
  final bool active;

  /// Nulo quando o membro não tem acesso ao app.
  final String? login;
}

/// Todos, inclusive os desativados, na ordem do backend. É relido a cada
/// visita à tela.
final membersProvider = FutureProvider.autoDispose<List<Member>>((ref) async {
  final json = await ref.watch(apiClientProvider).get('/api/members');
  return [
    for (final item in json! as List<dynamic>)
      Member.fromJson(item as Map<String, dynamic>),
  ];
});

/// Cria o membro, com [id] nulo, ou muda nele o que vier em [body].
Future<void> saveMember(
  ProviderContainer container, {
  int? id,
  required Map<String, Object> body,
}) => runMutation(MutationKey.member, () {
  final api = container.read(apiClientProvider);
  return id == null
      ? api.post('/api/members', body: body)
      : api.patch('/api/members/$id', body: body);
}, container: container);
