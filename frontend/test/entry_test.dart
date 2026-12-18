import 'dart:async';
import 'dart:convert';

import 'package:finance_app/core/routing/app_shell.dart';
import 'package:finance_app/shared/navigation_rail.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

const failureMessage = 'Não foi possível entrar. Tente de novo.';

http.Response meResponse(
  String? memberName, {
  List<String> permissions = const ['insights:read'],
}) => http.Response(
  jsonEncode({
    'username': 'maria',
    'memberName': memberName,
    'permissions': permissions,
  }),
  200,
);

/// Tempo de sobra para uma nova tentativa, se houvesse.
Future<void> letTimePass(WidgetTester tester) async {
  for (var i = 0; i < 20; i++) {
    await tester.pump(const Duration(seconds: 10));
  }
}

Future<void> pumpWith(
  WidgetTester tester,
  FakeApi api, {
  String location = '/',
}) => pumpApp(tester, location: location, overrides: [apiOverride(api)]);

void main() {
  testWidgets('com sessão: casca, menu e o nome do membro', (tester) async {
    final api = FakeApi(() async => meResponse('Maria Silva'));

    await pumpWith(tester, api);

    expect(find.byType(AppNavigationRail), findsOneWidget);
    expect(find.text('Início'), findsOneWidget);
    expect(find.text('Maria Silva'), findsOneWidget);
    expect(find.text('M'), findsOneWidget);
    expect(api.calls, hasLength(1));
    expect(api.navigations, isEmpty);
  });

  testWidgets('sem nome de membro, mostra o username', (tester) async {
    await pumpWith(tester, FakeApi(() async => meResponse(null)));

    expect(find.text('maria'), findsOneWidget);
  });

  testWidgets('sem sessão: a página vai ao login, sem mensagem de falha', (
    tester,
  ) async {
    final api = FakeApi(() async => http.Response('', 401));

    await pumpWith(tester, api);
    await letTimePass(tester);

    expect(api.navigations, [loginUrl]);
    expect(api.calls, hasLength(1));
    expect(find.text(failureMessage), findsNothing);
  });

  for (final location in ['/?login-erro=x', '/cadastros?login-erro=falha']) {
    testWidgets('volta com erro em $location: nenhuma chamada', (tester) async {
      final api = FakeApi(() async => meResponse(null));

      await pumpWith(tester, api, location: location);
      await letTimePass(tester);

      expect(find.text(failureMessage), findsOneWidget);
      expect(find.byType(AppNavigationRail), findsNothing);
      expect(api.calls, isEmpty);
      expect(api.navigations, isEmpty);

      await tester.tap(find.widgetWithText(FilledButton, 'Entrar'));
      await tester.pumpAndSettle();

      expect(api.navigations, [loginUrl]);
      expect(api.replaced, [false]);
      expect(api.calls, isEmpty);
    });
  }

  final failures = <String, Future<http.Response> Function()>{
    'rede': () async => throw http.ClientException('sem rede'),
    '500': () async => http.Response('', 500),
    '200 que não é JSON': () async => http.Response('<html>', 200),
  };
  for (final MapEntry(key: name, value: respond) in failures.entries) {
    testWidgets('API falha ($name): mensagem, uma única chamada', (
      tester,
    ) async {
      final api = FakeApi(respond);

      await pumpWith(tester, api);
      await letTimePass(tester);

      expect(find.text(failureMessage), findsOneWidget);
      expect(find.text('Entrar'), findsOneWidget);
      expect(api.calls, hasLength(1));
      expect(api.navigations, isEmpty);
    });
  }

  testWidgets('a espera e a falha são anunciadas pelo leitor de tela', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final response = Completer<http.Response>();

    await pumpWith(tester, FakeApi(() => response.future));
    expect(
      tester.getSemantics(find.text('Carregando…')),
      isSemantics(isLiveRegion: true),
    );

    response.complete(http.Response('', 500));
    await tester.pumpAndSettle();
    expect(
      tester.getSemantics(find.text(failureMessage)),
      isSemantics(isLiveRegion: true),
    );
    semantics.dispose();
  });

  testWidgets('o título do documento é o da tela', (tester) async {
    await pumpWith(
      tester,
      FakeApi(() async => meResponse(null, permissions: ['account:write'])),
    );
    String title() => tester.widgetList<Title>(find.byType(Title)).last.title;

    expect(title(), 'Início · Controle Financeiro');

    await tester.tap(find.byIcon(Icons.folder_outlined));
    await tester.pumpAndSettle();
    expect(title(), 'Cadastros · Controle Financeiro');
  });

  testWidgets('enquanto espera, não mostra menu nem falha', (tester) async {
    final response = Completer<http.Response>();
    final api = FakeApi(() => response.future);

    await pumpWith(tester, api);

    expect(find.text('Carregando…'), findsOneWidget);
    expect(find.byType(AppNavigationRail), findsNothing);
    expect(find.text(failureMessage), findsNothing);

    response.complete(meResponse(null));
    await tester.pumpAndSettle();

    expect(find.byType(AppShell), findsOneWidget);
    expect(find.byType(AppNavigationRail), findsOneWidget);
  });

  testWidgets('navegar não pergunta a sessão de novo', (tester) async {
    final api = FakeApi(() async => meResponse(null));

    await pumpWith(tester, api, location: '/cadastros');
    await tester.tap(find.text('Ir para o Início'));
    await tester.pumpAndSettle();

    expect(currentLocation(tester), '/');
    expect(api.calls, hasLength(1));
  });
}
