import 'package:finance_app/core/app_provider_scope.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// Monta [scope] em volta de um provider que sempre falha, deixa passar tempo
/// de sobra para novas tentativas e devolve quantas chamadas houve.
Future<int> countCalls(
  WidgetTester tester,
  Widget Function(Widget child) scope,
) async {
  var calls = 0;
  final failing = FutureProvider<int>((ref) async {
    calls++;
    // `Exception`, não `Error`: o retry padrão do Riverpod ignora `Error`.
    throw Exception('erro da API');
  });

  await tester.pumpWidget(
    scope(
      Consumer(
        builder: (context, ref, _) => Text(
          ref.watch(failing).hasError ? 'erro' : 'carregando',
          textDirection: TextDirection.ltr,
        ),
      ),
    ),
  );
  for (var i = 0; i < 20; i++) {
    await tester.pump(const Duration(seconds: 10));
  }

  expect(find.text('erro'), findsOneWidget);
  return calls;
}

void main() {
  testWidgets('provider com erro faz uma única chamada', (tester) async {
    final calls = await countCalls(
      tester,
      (child) => AppProviderScope(child: child),
    );

    expect(calls, 1);
  });

  testWidgets('controle: o ProviderScope padrão tentaria de novo', (
    tester,
  ) async {
    final calls = await countCalls(
      tester,
      (child) => ProviderScope(child: child),
    );

    expect(calls, greaterThan(1));
  });
}
