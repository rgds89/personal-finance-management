import 'package:material_ui/material_ui.dart';

import '../core/theme/tokens.dart';
import 'focus_ring.dart';

/// Não há sessão e ela não veio sozinha: só o botão tenta de novo (AD-13).
class EntryFailure extends StatelessWidget {
  const EntryFailure({super.key, required this.message, required this.onLogin});

  final String message;

  final VoidCallback onLogin;

  @override
  Widget build(BuildContext context) => Scaffold(
    body: Center(
      child: Padding(
        padding: AppSizes.pagePadding,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          spacing: AppSizes.gap,
          children: [
            Semantics(
              liveRegion: true,
              child: Text(
                message,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.bodyLarge,
              ),
            ),
            FocusRing(
              child: FilledButton(
                onPressed: onLogin,
                child: const Text('Entrar'),
              ),
            ),
          ],
        ),
      ),
    ),
  );
}
