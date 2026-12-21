import 'package:material_ui/material_ui.dart';

import '../core/theme/tokens.dart';
import 'focus_ring.dart';

/// O aviso de uma leitura em andamento ou de uma lista vazia.
class ListNote extends StatelessWidget {
  const ListNote(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.topLeft,
    child: Semantics(liveRegion: true, child: Text(text)),
  );
}

/// A leitura que falhou, com o caminho para tentar de novo.
class ListFailure extends StatelessWidget {
  const ListFailure({super.key, required this.message, required this.onRetry});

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
