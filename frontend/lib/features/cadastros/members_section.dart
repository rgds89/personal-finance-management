import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/members_providers.dart';
import 'cadastro_section.dart';
import 'member_dialog.dart';

/// A seção Membros de Cadastros. Sem [canWrite], só a lista.
class MembersSection extends ConsumerWidget {
  const MembersSection({super.key, required this.canWrite});

  final bool canWrite;

  @override
  Widget build(BuildContext context, WidgetRef ref) => CadastroSection<Member>(
    newLabel: '+ Novo membro',
    onNew: canWrite ? () => showMemberDialog(context) : null,
    items: ref.watch(membersProvider),
    onRetry: () => ref.invalidate(membersProvider),
    emptyText: 'Nenhum membro cadastrado.',
    itemBuilder: (member) =>
        _Row(key: ValueKey(member.id), member: member, canWrite: canWrite),
  );
}

class _Row extends StatelessWidget {
  const _Row({super.key, required this.member, required this.canWrite});

  final Member member;
  final bool canWrite;

  String get _details {
    if (member.login case final login?) {
      return '${member.type.label} · Login: $login';
    }
    return member.type == MemberType.person
        ? '${member.type.label} · Sem login'
        : member.type.label;
  }

  @override
  Widget build(BuildContext context) => CadastroRow(
    name: member.name,
    details: _details,
    inactiveLabel: member.active ? null : 'Desativado',
    onEdit: canWrite ? () => showMemberDialog(context, member: member) : null,
  );
}
