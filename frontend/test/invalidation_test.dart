import 'dart:async';

import 'package:finance_app/core/app_provider_scope.dart';
import 'package:finance_app/core/data/invalidation.dart';
import 'package:finance_app/core/data/resource_providers.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('o mapa liga cada mutação aos recursos do AD-12', () {
    const planning = {
      Resource.headroom,
      Resource.occurrences,
      Resource.payslips,
      Resource.simulation,
    };
    expect(invalidationMap, {
      MutationKey.importFile: Resource.values.toSet(),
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
      MutationKey.planning: planning,
      MutationKey.payroll: planning,
      MutationKey.settings: {Resource.headroom, Resource.indicators},
      MutationKey.member: {Resource.members, Resource.session},
      MutationKey.account: {Resource.accounts},
    });
  });

  test('invalida só os providers dos recursos da mutação', () async {
    final builds = <String, int>{};
    Provider<int> counted(String name) =>
        Provider((ref) => builds[name] = (builds[name] ?? 0) + 1);

    final ledger = counted('ledger');
    final dashboard = counted('dashboard');
    final headroom = counted('headroom');
    final byMonth = Provider.family<int, String>(
      (ref, month) => builds[month] = (builds[month] ?? 0) + 1,
    );
    final container = ProviderContainer.test();
    final all = [ledger, dashboard, headroom, byMonth('2026-12')];
    for (final provider in all) {
      container.listen(provider, (_, _) {});
    }

    final result = await runMutation(
      MutationKey.classification,
      () async => 'ok',
      container: container,
      registry: {
        Resource.ledgerEntries: [ledger],
        Resource.dashboard: [dashboard],
        Resource.occurrences: [byMonth],
        Resource.headroom: [headroom],
      },
    );
    for (final provider in all) {
      container.read(provider);
    }

    expect(result, 'ok');
    expect(builds, {'ledger': 2, 'dashboard': 2, 'headroom': 1, '2026-12': 2});
  });

  test('só invalida depois que a ação conclui', () async {
    final events = <String>[];
    final provider = Provider((ref) {
      ref.onDispose(() => events.add('invalidação'));
      return 0;
    });
    final container = ProviderContainer.test()..listen(provider, (_, _) {});

    await runMutation(
      MutationKey.settings,
      () async {
        await Future<void>.delayed(Duration.zero);
        events.add('ação');
      },
      container: container,
      registry: {
        Resource.headroom: [provider],
      },
    );

    expect(events, ['ação', 'invalidação']);
  });

  test('sem registro, usa o registro do app', () async {
    var builds = 0;
    final provider = Provider((ref) => ++builds);
    final container = ProviderContainer.test()..listen(provider, (_, _) {});
    final previous = resourceProviders[Resource.headroom];
    resourceProviders[Resource.headroom] = [...?previous, provider];
    addTearDown(() {
      if (previous == null) {
        resourceProviders.remove(Resource.headroom);
      } else {
        resourceProviders[Resource.headroom] = previous;
      }
    });

    await runMutation(MutationKey.settings, () async {}, container: container);

    expect(container.read(provider), 2);
  });

  testWidgets('invalida mesmo se quem chamou sair da tela durante a ação', (
    tester,
  ) async {
    var builds = 0;
    final provider = Provider((ref) => ++builds);
    final action = Completer<void>();
    late Future<void> mutation;

    await tester.pumpWidget(
      AppProviderScope(
        child: Consumer(
          builder: (context, ref, _) => GestureDetector(
            onTap: () => mutation = runMutation(
              MutationKey.settings,
              () => action.future,
              container: ProviderScope.containerOf(context),
              registry: {
                Resource.headroom: [provider],
              },
            ),
            child: Text(
              'salvar ${ref.watch(provider)}',
              textDirection: TextDirection.ltr,
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('salvar 1'));
    await tester.pumpWidget(const AppProviderScope(child: SizedBox()));
    expect(find.byType(GestureDetector), findsNothing);

    action.complete();
    await tester.pump();
    await expectLater(mutation, completes);

    final container = ProviderScope.containerOf(
      tester.element(find.byType(SizedBox)),
    );
    expect(container.read(provider), 2);
  });

  test('mutação sem entrada falha antes de rodar a ação', () async {
    var ran = false;

    await expectLater(
      runMutation(
        const MutationKey('semEntrada'),
        () async => ran = true,
        container: ProviderContainer.test(),
      ),
      throwsA(isA<MissingInvalidationEntry>()),
    );
    expect(ran, isFalse);
  });

  test('ação que falha não invalida nada e a exceção sobe', () async {
    final error = Exception('recusado');
    var builds = 0;
    final provider = Provider((ref) => ++builds);
    final container = ProviderContainer.test()..listen(provider, (_, _) {});

    await expectLater(
      runMutation<void>(
        MutationKey.importFile,
        () async => throw error,
        container: container,
        registry: {
          Resource.balances: [provider],
        },
      ),
      throwsA(same(error)),
    );
    expect(container.read(provider), 1);
  });
}
