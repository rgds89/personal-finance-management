import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/me_providers.dart';
import '../../core/routing/app_route.dart';
import '../../core/theme/tokens.dart';
import '../../shared/page_header.dart';
import 'members_section.dart';

/// Cadastros. Por enquanto só os membros; contas e cartões vêm na história 10.
class CadastrosPage extends ConsumerWidget {
  const CadastrosPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final permissions = ref.watch(meProvider).value?.permissions ?? const {};
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: AppSizes.gap,
      children: [
        PageHeader(title: AppRoute.cadastros.title),
        if (permissions.contains('member:read'))
          Expanded(
            child: MembersSection(
              canWrite: permissions.contains('member:write'),
            ),
          ),
      ],
    );
  }
}
