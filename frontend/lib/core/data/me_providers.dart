import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../api/api_client.dart';
import '../api/me.dart';

final apiClientProvider = Provider<ApiClient>((ref) => ApiClient.platform());

/// A sessão. Uma única chamada por abertura do app: sem retry (AD-13).
final meProvider = FutureProvider<Me>(
  (ref) => ref.watch(apiClientProvider).getMe(),
);
