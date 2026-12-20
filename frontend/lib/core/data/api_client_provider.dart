import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../api/api_client.dart';

/// O `ApiClient` do app. Não é dado de recurso: nenhuma mutação o invalida.
final apiClientProvider = Provider<ApiClient>((ref) => ApiClient.platform());
