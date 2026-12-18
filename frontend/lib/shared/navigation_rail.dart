import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

import '../core/motion.dart';
import '../core/theme/tokens.dart';
import 'focus_ring.dart';

/// Um item do menu.
final class RailDestination {
  const RailDestination({
    required this.label,
    required this.icon,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final IconData icon;
  final bool selected;
  final VoidCallback onTap;
}

/// O `navigation-rail` do DESIGN.md: trilho só com ícones, que o primeiro item
/// expande em gaveta com os nomes. O `NavigationRail` do M3 não tem divisor
/// entre grupos nem deixa contornar o item inteiro com o anel de foco.
class AppNavigationRail extends StatelessWidget {
  const AppNavigationRail({
    super.key,
    required this.expanded,
    required this.onToggle,
    required this.groups,
  });

  final bool expanded;
  final VoidCallback onToggle;

  /// Grupo vazio não aparece, nem o seu divisor.
  final List<List<RailDestination>> groups;

  @override
  Widget build(BuildContext context) {
    final visible = groups.where((group) => group.isNotEmpty);
    return AnimatedContainer(
      duration: motionDuration(context, AppDurations.rail),
      width: expanded
          ? math.min(AppSizes.railExpanded, MediaQuery.sizeOf(context).width)
          : AppSizes.railCollapsed,
      child: Material(
        color: Theme.of(context).colorScheme.surfaceContainer,
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(
            horizontal: AppSizes.railPadding,
            vertical: AppSizes.railPaddingVertical,
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: AppSizes.railPadding,
            children: [
              _RailItem(
                label: expanded ? 'Recolher menu' : 'Expandir menu',
                icon: expanded ? Icons.menu_open : Icons.menu,
                expanded: expanded,
                toggle: true,
                onTap: onToggle,
              ),
              for (final (index, group) in visible.indexed) ...[
                if (index > 0) const Divider(height: 1),
                for (final destination in group)
                  _RailItem(
                    label: destination.label,
                    icon: destination.icon,
                    expanded: expanded,
                    selected: destination.selected,
                    onTap: destination.onTap,
                  ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

class _RailItem extends StatelessWidget {
  const _RailItem({
    required this.label,
    required this.icon,
    required this.expanded,
    required this.onTap,
    this.selected = false,
    this.toggle = false,
  });

  final String label;
  final IconData icon;
  final bool expanded;
  final bool selected;

  /// O item que expande e recolhe o menu.
  final bool toggle;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final indicator = BoxDecoration(
      color: selected ? colors.secondaryContainer : null,
      borderRadius: BorderRadius.circular(AppRadius.full),
    );
    final glyph = Icon(
      icon,
      color: selected ? colors.tertiary : colors.onSurfaceVariant,
    );

    return MergeSemantics(
      child: Semantics(
        button: true,
        label: label,
        selected: toggle ? null : selected,
        expanded: toggle ? expanded : null,
        child: FocusRing(
          radius: AppRadius.full,
          child: InkWell(
            onTap: onTap,
            customBorder: const StadiumBorder(),
            child: ExcludeSemantics(
              child: expanded
                  ? Ink(
                      height: AppSizes.railItem,
                      decoration: indicator,
                      child: Row(
                        children: [
                          SizedBox(width: AppSizes.railItem, child: glyph),
                          Expanded(
                            child: Text(
                              label,
                              maxLines: 1,
                              softWrap: false,
                              overflow: TextOverflow.clip,
                              style: theme.textTheme.labelLarge?.copyWith(
                                color: selected
                                    ? colors.onSecondaryContainer
                                    : colors.onSurfaceVariant,
                              ),
                            ),
                          ),
                        ],
                      ),
                    )
                  : SizedBox(
                      height: AppSizes.railItemCollapsedHeight,
                      // À esquerda, onde o ícone fica com o menu aberto:
                      // centralizado, ele saltaria para o meio da gaveta que
                      // ainda está fechando.
                      child: Align(
                        alignment: Alignment.centerLeft,
                        child: Ink(
                          width: AppSizes.railItem,
                          height: AppSizes.railIndicatorHeight,
                          decoration: indicator,
                          child: glyph,
                        ),
                      ),
                    ),
            ),
          ),
        ),
      ),
    );
  }
}
