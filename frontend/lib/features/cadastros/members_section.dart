import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/members_providers.dart';
import '../../core/theme/tokens.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';
import '../../shared/list_states.dart';
import 'member_dialog.dart';

/// A seção Membros de Cadastros. Sem [canWrite], só a lista.
class MembersSection extends ConsumerWidget {
  const MembersSection({super.key, required this.canWrite});

  final bool canWrite;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: AppSizes.gap,
      children: [
        if (canWrite)
          Align(
            alignment: Alignment.centerRight,
            child: FocusRing(
              child: FilledButton(
                onPressed: () => showMemberDialog(context),
                child: const Text('+ Novo membro'),
              ),
            ),
          ),
        Expanded(
          child: switch (ref.watch(membersProvider)) {
            // Na releitura o Riverpod mantém o erro anterior, só que carregando.
            AsyncError(isLoading: true) => const ListNote('Carregando…'),
            AsyncError(:final error) => ListFailure(
              message: apiErrorMessage(error),
              onRetry: () => ref.invalidate(membersProvider),
            ),
            AsyncValue(:final value?) when value.isEmpty => const ListNote(
              'Nenhum membro cadastrado.',
            ),
            AsyncValue(:final value?) => _List(value, canWrite: canWrite),
            _ => const ListNote('Carregando…'),
          },
        ),
      ],
    );
  }
}

class _List extends StatelessWidget {
  const _List(this.members, {required this.canWrite});

  final List<Member> members;
  final bool canWrite;

  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.topCenter,
    child: Card(
      margin: EdgeInsets.zero,
      child: ListView.separated(
        shrinkWrap: true,
        itemCount: members.length,
        separatorBuilder: (context, index) => const Divider(height: 1),
        itemBuilder: (context, index) => _Row(
          key: ValueKey(members[index].id),
          member: members[index],
          canWrite: canWrite,
        ),
      ),
    ),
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
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.textTheme.bodySmall?.copyWith(
      color: theme.colorScheme.onSurfaceVariant,
    );
    return Semantics(
      container: true,
      explicitChildNodes: true,
      child: Padding(
        padding: const EdgeInsets.all(AppSizes.gap),
        child: Row(
          spacing: AppSizes.gap,
          children: [
            // Nome, dados e situação são lidos juntos.
            Expanded(
              child: MergeSemantics(
                child: Row(
                  spacing: AppSizes.gap,
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(member.name, style: theme.textTheme.bodyLarge),
                          Text(_details, style: muted),
                        ],
                      ),
                    ),
                    if (!member.active) Text('Desativado', style: muted),
                  ],
                ),
              ),
            ),
            if (canWrite)
              FocusRing(
                child: TextButton(
                  onPressed: () => showMemberDialog(context, member: member),
                  child: Text(
                    'Editar',
                    semanticsLabel: 'Editar ${member.name}',
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
