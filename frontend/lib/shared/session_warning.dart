import 'dart:async';

import 'package:flutter/foundation.dart' show ValueListenable;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../core/api/api_failure.dart';
import '../core/data/me_providers.dart';
import '../core/session/session_timing.dart';
import '../core/theme/tokens.dart';
import 'api_error.dart';
import 'focus_ring.dart';

/// Abre o aviso de sessão 2 minutos antes de ela expirar. O tempo recomeça a
/// cada requisição; o relógio daqui nunca chama o backend (AD-13).
class SessionWarning extends ConsumerStatefulWidget {
  const SessionWarning({super.key, required this.child});

  final Widget child;

  @override
  ConsumerState<SessionWarning> createState() => _SessionWarningState();
}

class _SessionWarningState extends ConsumerState<SessionWarning> {
  late final ValueListenable<int> _renewals;
  Timer? _timer;
  bool _open = false;

  @override
  void initState() {
    super.initState();
    _renewals = ref.read(apiClientProvider).sessionRenewals
      ..addListener(_restart);
    _restart();
  }

  @override
  void dispose() {
    _renewals.removeListener(_restart);
    _timer?.cancel();
    super.dispose();
  }

  void _restart() {
    _timer?.cancel();
    _timer = Timer(sessionWarningDelay, _warn);
  }

  Future<void> _warn() async {
    if (_open || !mounted) return;
    _open = true;
    // Só "Continuar" fecha: clique fora e Esc não.
    await showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (context) => const _SessionDialog(),
    );
    _open = false;
  }

  @override
  Widget build(BuildContext context) => widget.child;
}

class _SessionDialog extends ConsumerStatefulWidget {
  const _SessionDialog();

  @override
  ConsumerState<_SessionDialog> createState() => _SessionDialogState();
}

class _SessionDialogState extends ConsumerState<_SessionDialog> {
  bool _calling = false;
  String? _failure;

  Future<void> _continue() async {
    if (_calling) return;
    setState(() {
      _calling = true;
      _failure = null;
    });
    try {
      await ref.read(apiClientProvider).getMe();
      if (mounted) Navigator.of(context).pop();
    } on Unauthenticated {
      // A sessão já tinha expirado: a página está indo para o login.
    } catch (error) {
      if (mounted) {
        setState(() {
          _calling = false;
          _failure = apiErrorMessage(error);
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
    title: const Text('Sua sessão expira em 2 minutos'),
    content: Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.start,
      spacing: AppSizes.gapSmall,
      children: [
        const Text('o que não foi salvo será perdido'),
        if (_failure case final failure?)
          Semantics(liveRegion: true, child: Text(failure)),
      ],
    ),
    actions: [
      FocusRing(
        child: TextButton(
          autofocus: true,
          onPressed: _continue,
          child: const Text('Continuar'),
        ),
      ),
    ],
  );
}
