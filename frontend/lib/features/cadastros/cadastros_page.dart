import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/me_providers.dart';
import '../../core/motion.dart';
import '../../core/routing/app_route.dart';
import '../../core/theme/tokens.dart';
import '../../shared/focus_ring.dart';
import '../../shared/page_header.dart';
import 'accounts_section.dart';
import 'members_section.dart';

/// Cadastros, uma aba por cadastro que o perfil pode ler, na ordem da IA.
class CadastrosPage extends ConsumerWidget {
  const CadastrosPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final permissions = ref.watch(meProvider).value?.permissions ?? const {};
    final sections = {
      if (permissions.contains('account:read'))
        'Contas e cartões': AccountsSection(
          canWrite: permissions.contains('account:write'),
        ),
      if (permissions.contains('member:read'))
        'Membros': MembersSection(
          canWrite: permissions.contains('member:write'),
        ),
    };
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: AppSizes.gap,
      children: [
        PageHeader(title: AppRoute.cadastros.title),
        if (sections.isNotEmpty)
          Expanded(
            child: DefaultTabController(
              length: sections.length,
              animationDuration: motionDuration(context, AppDurations.rail),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: AppSizes.gapSmall,
                children: [
                  TabBar(
                    isScrollable: true,
                    tabAlignment: TabAlignment.start,
                    tabs: [
                      for (final title in sections.keys)
                        Tab(
                          child: FocusRing(
                            fromAncestor: true,
                            child: Padding(
                              padding: const EdgeInsets.all(AppSizes.gapSmall),
                              child: Text(title),
                            ),
                          ),
                        ),
                    ],
                  ),
                  Expanded(child: _Selected(sections.values.toList())),
                ],
              ),
            ),
          ),
      ],
    );
  }
}

/// Só a seção da aba escolhida. Um `TabBarView` rolaria na horizontal quando o
/// foco ou a rolagem procurasse um controle dela.
class _Selected extends StatelessWidget {
  const _Selected(this.sections);

  final List<Widget> sections;

  @override
  Widget build(BuildContext context) {
    final controller = DefaultTabController.of(context);
    return ListenableBuilder(
      listenable: controller,
      builder: (context, child) => sections[controller.index],
    );
  }
}
