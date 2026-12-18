import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../core/data/me_providers.dart';
import '../core/theme/tokens.dart';

/// O `page-header` do DESIGN.md: título da tela e quem está logado.
class PageHeader extends ConsumerWidget {
  const PageHeader({super.key, this.title});

  final String? title;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final theme = Theme.of(context);
    final name = ref.watch(meProvider).value?.displayName;

    return ConstrainedBox(
      constraints: const BoxConstraints(minHeight: AppSizes.headerHeight),
      // O título toma a sobra e o usuário fica à direita, sem passar da metade.
      child: LayoutBuilder(
        builder: (context, constraints) => Row(
          children: [
            Expanded(
              child: title == null
                  ? const SizedBox.shrink()
                  : Semantics(
                      header: true,
                      child: Text(title!, style: theme.textTheme.headlineSmall),
                    ),
            ),
            if (name != null)
              ConstrainedBox(
                constraints: BoxConstraints(maxWidth: constraints.maxWidth / 2),
                child: _User(name),
              ),
          ],
        ),
      ),
    );
  }
}

class _User extends StatelessWidget {
  const _User(this.name);

  final String name;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    return Row(
      mainAxisSize: MainAxisSize.min,
      spacing: AppSizes.gapSmall,
      children: [
        // A inicial repete o nome: só o nome é lido.
        ExcludeSemantics(
          child: Container(
            width: AppSizes.avatar,
            height: AppSizes.avatar,
            alignment: Alignment.center,
            decoration: BoxDecoration(
              color: colors.secondaryContainer,
              shape: BoxShape.circle,
            ),
            child: Text(
              name.characters.take(1).toString().toUpperCase(),
              style: theme.textTheme.labelLarge?.copyWith(
                color: colors.onSecondaryContainer,
              ),
            ),
          ),
        ),
        Flexible(
          child: Text(
            name,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: theme.textTheme.bodyMedium?.copyWith(
              color: colors.onSurfaceVariant,
            ),
          ),
        ),
      ],
    );
  }
}
