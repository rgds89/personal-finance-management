import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../api/me.dart';
import 'api_client_provider.dart';

export 'api_client_provider.dart';

/// A sessão. Uma única chamada por abertura do app: sem retry (AD-13).
final meProvider = FutureProvider<Me>(
  (ref) => ref.watch(apiClientProvider).getMe(),
);
