import 'package:flutter_riverpod/misc.dart' show ProviderOrFamily;

import 'invalidation.dart';

/// Providers de dados de cada recurso. A história que criar um
/// `<recurso>_providers.dart` registra aqui os seus; sem isso, a mutação não os
/// invalida.
final Map<Resource, List<ProviderOrFamily>> resourceProviders = {};
