import 'package:flutter_riverpod/misc.dart' show ProviderOrFamily;

import 'accounts_providers.dart';
import 'invalidation.dart';
import 'me_providers.dart';
import 'members_providers.dart';

/// Providers de dados de cada recurso. A história que criar um
/// `<recurso>_providers.dart` registra aqui os seus; sem isso, a mutação não os
/// invalida.
final Map<Resource, List<ProviderOrFamily>> resourceProviders = {
  Resource.accounts: [accountsProvider],
  Resource.members: [membersProvider],
  Resource.session: [meProvider],
};

/// Arquivos `*_providers.dart` que ficam fora do mapa, cada um com o motivo. Um
/// teste falha para o arquivo que não está nem aqui nem em [resourceProviders].
const Map<String, String> unregisteredProviderFiles = {
  'imports_providers.dart':
      'só o seletor de arquivo e o envio: não guarda dado do servidor',
};
