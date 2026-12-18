import 'package:flutter_riverpod/misc.dart' show ProviderOrFamily;

import 'invalidation.dart';

/// Providers de dados de cada recurso. A história que criar um
/// `<recurso>_providers.dart` registra aqui os seus; sem isso, a mutação não os
/// invalida.
final Map<Resource, List<ProviderOrFamily>> resourceProviders = {};

/// Arquivos `*_providers.dart` que ficam fora do mapa, cada um com o motivo. Um
/// teste falha para o arquivo que não está nem aqui nem em [resourceProviders].
const Map<String, String> unregisteredProviderFiles = {
  'me_providers.dart':
      'sessão: nenhuma mutação muda o /api/me; permissões só no próximo login',
};
