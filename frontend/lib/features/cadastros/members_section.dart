import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/members_providers.dart';
import '../../core/theme/tokens.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';
import 'member_dialog.dart';

/// A seção Membros de Cadastros. Sem [canWrite], só a lista.
class MembersSection extends ConsumerWidget {
  const MembersSection({super.key, required this.canWrite});

  final bool canWrite;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: AppSizes.gap,
      children: [
        Row(
          spacing: AppSizes.gap,
          children: [
            Expanded(
              child: Semantics(
                header: true,
                child: Text('Membros', style: theme.textTheme.titleMedium),
              ),
            ),
            if (canWrite)
              FocusRing(
                child: FilledButton(
                  onPressed: () => showMemberDialog(context),
                  child: const Text('+ Novo membro'),
                ),
              ),
          ],
        ),
        Expanded(
          child: switch (ref.watch(membersProvider)) {
            // Na releitura o Riverpod mantém o erro anterior, só que carregando.
            AsyncError(isLoading: true) => const _Note('Carregando…'),
            AsyncError(:final error) => _Failure(
              message: apiErrorMessage(error),
              onRetry: () => ref.invalidate(membersProvider),
            ),
            AsyncValue(:final value?) when value.isEmpty => const _Note(
              'Nenhum membro cadastrado.',
            ),
            AsyncValue(:final value?) => _List(value, canWrite: canWrite),
            _ => const _Note('Carregando…'),
          },
        ),
      ],
    );
  }
}

class _Note extends StatelessWidget {
  const _Note(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.topLeft,
    child: Semantics(liveRegion: true, child: Text(text)),
  );
}

class _Failure extends StatelessWidget {
  const _Failure({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.topLeft,
    child: Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.start,
      spacing: AppSizes.gapSmall,
      children: [
        Semantics(liveRegion: true, child: Text(message)),
        FocusRing(
          child: OutlinedButton(
            onPressed: onRetry,
            child: const Text('Tentar de novo'),
          ),
        ),
      ],
    ),
  );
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
