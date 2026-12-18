import 'package:material_ui/material_ui.dart';

import '../core/theme/tokens.dart';
import 'focus_ring.dart';

/// Rota que o perfil não abre.
class AccessDenied extends StatelessWidget {
  const AccessDenied({super.key, required this.onHome});

  final VoidCallback onHome;

  @override
  Widget build(BuildContext context) => Center(
    child: Column(
      mainAxisSize: MainAxisSize.min,
      spacing: AppSizes.gap,
      children: [
        Semantics(
          header: true,
          child: Text(
            'Você não tem acesso a esta área',
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.headlineSmall,
          ),
        ),
        FocusRing(
          child: TextButton(
            onPressed: onHome,
            child: const Text('Ir para o Início'),
          ),
        ),
      ],
    ),
  );
}
