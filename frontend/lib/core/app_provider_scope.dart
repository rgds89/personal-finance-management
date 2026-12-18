import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Nenhuma chamada à API sem ação do usuário (AD-13): provider com erro não é
/// tentado de novo.
Duration? noRetry(int retryCount, Object error) => null;

/// O `ProviderScope` do app.
class AppProviderScope extends StatelessWidget {
  const AppProviderScope({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) =>
      ProviderScope(retry: noRetry, child: child);
}
