/// Mapa de invalidação (AD-12): cada mutação declara os recursos que afeta.
library;

import 'package:flutter_riverpod/flutter_riverpod.dart' show ProviderContainer;
import 'package:flutter_riverpod/misc.dart' show ProviderOrFamily;

import 'resource_providers.dart';

/// Dados do servidor que uma mutação pode deixar velhos.
enum Resource {
  /// Saldos.
  balances,

  /// Fôlego.
  headroom,

  /// Alertas de conciliação.
  reconciliationAlerts,

  /// Histórico de importações.
  importHistory,

  /// Lançamentos.
  ledgerEntries,

  /// Painel do mês.
  dashboard,

  /// Ocorrências.
  occurrences,

  /// Holerites.
  payslips,

  /// Simulação de compra.
  simulation,

  /// Indicadores.
  indicators,

  /// Membros da família.
  members,

  /// Contas e cartões.
  accounts,

  /// Quem está logado: o `/api/me`.
  session,
}

/// Identifica uma mutação. Não é um enum para que uma chave sem entrada no mapa
/// seja um erro possível de provocar, e não só de imaginar.
final class MutationKey {
  const MutationKey(this.name);

  static const importFile = MutationKey('importFile');
  static const adjustment = MutationKey('adjustment');
  static const classification = MutationKey('classification');
  static const planning = MutationKey('planning');
  static const payroll = MutationKey('payroll');
  static const settings = MutationKey('settings');
  static const member = MutationKey('member');
  static const account = MutationKey('account');

  final String name;

  @override
  String toString() => 'MutationKey($name)';
}

const _planningResources = {
  Resource.headroom,
  Resource.occurrences,
  Resource.payslips,
  Resource.simulation,
};

const Map<MutationKey, Set<Resource>> invalidationMap = {
  MutationKey.importFile: {...Resource.values},
  MutationKey.adjustment: {
    Resource.balances,
    Resource.headroom,
    Resource.reconciliationAlerts,
    Resource.importHistory,
  },
  MutationKey.classification: {
    Resource.ledgerEntries,
    Resource.dashboard,
    Resource.occurrences,
  },
  MutationKey.planning: _planningResources,
  MutationKey.payroll: _planningResources,
  MutationKey.settings: {Resource.headroom, Resource.indicators},
  // O `memberName` do cabeçalho vem do cadastro.
  MutationKey.member: {Resource.members, Resource.session},
  MutationKey.account: {Resource.accounts},
};

/// Uma mutação foi chamada sem entrada em [invalidationMap].
class MissingInvalidationEntry extends Error {
  MissingInvalidationEntry(this.key);

  final MutationKey key;

  @override
  String toString() => 'Mutação sem entrada no mapa de invalidação: $key';
}

/// Toda mutação passa por aqui. Roda [action] e, se ela concluir, invalida em
/// [container] os providers dos recursos de [key]. O container é o do app
/// (`ProviderScope.containerOf`), que sobrevive à tela: o `ref` de quem chamou
/// pode ser descartado durante a ação. Sem entrada no mapa, falha antes da ação;
/// se a ação lançar, nada é invalidado. [registry] só é trocado em teste.
Future<T> runMutation<T>(
  MutationKey key,
  Future<T> Function() action, {
  required ProviderContainer container,
  Map<Resource, List<ProviderOrFamily>>? registry,
}) async {
  final resources = invalidationMap[key];
  if (resources == null) throw MissingInvalidationEntry(key);

  final result = await action();

  final providers = registry ?? resourceProviders;
  final affected = {for (final resource in resources) ...?providers[resource]};
  affected.forEach(container.invalidate);
  return result;
}
