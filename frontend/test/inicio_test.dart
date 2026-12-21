import 'dart:async';
import 'dart:convert';

import 'package:finance_app/core/session/login_error.dart';
import 'package:finance_app/core/theme/app_theme.dart';
import 'package:finance_app/core/theme/tokens.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

const heroTitle = 'Nenhuma importação ainda';
const heroMessage =
    'Fôlego, resumo do mês e saldos das contas aparecem aqui depois da '
    'primeira importação.';
final familiarMessage =
    'As contas ainda não foram cadastradas. Fale com o ${ownerName()}.';
const register = 'Cadastrar contas e cartões';
const registerHelp = 'Conta corrente e cartões de cada banco.';
const blocked = 'Disponível depois do passo 1.';

final primaryButton = find.widgetWithText(FilledButton, register);
final outlinedButton = find.widgetWithText(OutlinedButton, register);
final buttons = find.byWidgetPredicate((widget) => widget is ButtonStyleButton);
final importTitle = find.text('Importar');

/// O número do passo como o leitor de tela o ouve.
Finder step(int number, String state) =>
    find.bySemanticsLabel(RegExp('Passo $number, $state\\b'));

Map<String, Object?> account({
  String type = 'CHECKING',
  bool active = true,
  String name = 'Itaú',
}) => {
  'id': 1,
  'name': name,
  'type': type,
  'institution': null,
  'holderMemberId': null,
  'externalRef': null,
  'openingBalance': '0.00',
  'openingBalanceDate': null,
  'emergencyReserve': false,
  'closingDay': null,
  'dueDay': null,
  'creditLimit': null,
  'paymentAccountId': null,
  'importFormats': <String>[],
  'cards': <Object>[],
  'active': active,
  'version': 0,
};

http.Response json(Object body, [int status = 200]) => http.Response.bytes(
  utf8.encode(jsonEncode(body)),
  status,
  headers: {'content-type': 'application/json'},
);

/// Monta o app no Início sobre um backend de mentira: [accounts] é o que há
/// cadastrado, e [list], quando dado, responde o `GET /api/accounts`.
Future<FakeApi> pumpHome(
  WidgetTester tester, {
  Set<String> permissions = titular,
  List<Map<String, Object?>>? accounts,
  Future<http.Response> Function()? list,
}) async {
  final stored = [...?accounts];
  final api = FakeApi.handling((request) async {
    if (request.url.path == '/api/me') {
      return meResponse(null, permissions: permissions);
    }
    if (request.url.path == '/api/members') return json(const <Object>[]);
    if (request.method == 'POST') {
      stored.add(account());
      return json(account(), 201);
    }
    return list?.call() ?? Future.value(json(stored));
  });
  await pumpApp(tester, overrides: [apiOverride(api)]);
  return api;
}

/// Os círculos dos números, na ordem dos passos.
List<BoxDecoration> circles(WidgetTester tester) => [
  for (final container in tester.widgetList<Container>(
    find.descendant(
      of: find.byType(CustomScrollView),
      matching: find.byType(Container),
    ),
  ))
    if (container.decoration case final BoxDecoration decoration
        when decoration.shape == BoxShape.circle)
      decoration,
];

final primary = buildTheme(Brightness.light).colorScheme.primary;

/// O contorno da grade ao fundo do vazio.
final outline = find.descendant(
  of: find.byType(SliverFillRemaining),
  matching: find.byType(CustomPaint),
);

/// Onde há traços verticais no contorno: dois lados por coluna.
Set<double> outlineSides() {
  final sides = <double>{};
  expect(
    outline,
    paints..everything((method, arguments) {
      if (method == #drawPath) {
        final bounds = (arguments.first as Path).getBounds();
        if (bounds.width < 0.01) sides.add(bounds.left.roundToDouble());
      }
      return true;
    }),
  );
  return sides;
}

void useSize(WidgetTester tester, Size size) {
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
}

void main() {
  test('o nome do titular vem do build, com "titular" quando vazio', () {
    expect(ownerName(' Ana '), 'Ana');
    expect(ownerName(''), 'titular');
    expect(ownerName('  '), 'titular');
  });

  for (final (name, accounts) in [
    ('lista vazia', <Map<String, Object?>>[]),
    ('só desativadas', [account(active: false)]),
  ]) {
    testWidgets('titular sem conta ($name): hero e os dois passos', (
      tester,
    ) async {
      final semantics = tester.ensureSemantics();
      await pumpHome(tester, accounts: accounts);

      expect(find.text(heroTitle), findsOneWidget);
      expect(find.text(heroMessage), findsOneWidget);
      expect(find.text(registerHelp), findsOneWidget);
      expect(primaryButton, findsOneWidget);
      expect(importTitle, findsOneWidget);
      expect(find.text(blocked), findsOneWidget);
      // Nem o passo 2 nem o cabeçalho têm botão.
      expect(buttons, findsOneWidget);
      expect(step(1, 'disponível'), findsOneWidget);
      expect(step(2, 'indisponível'), findsOneWidget);
      expect(find.byIcon(Icons.check), findsNothing);
      // O número do passo 1 é cheio; o do passo 2, só contornado.
      final [first, second] = circles(tester);
      expect(first.color, primary);
      expect(first.border, isNull);
      expect(second.color, isNull);
      expect(second.border, isNotNull);
      semantics.dispose();
    });
  }

  for (final type in ['CHECKING', 'CREDIT_CARD', 'INVESTMENT', 'CASH']) {
    testWidgets('titular com conta $type: passo 1 feito, passo 2 em destaque', (
      tester,
    ) async {
      final semantics = tester.ensureSemantics();
      await pumpHome(tester, accounts: [account(type: type)]);

      expect(find.text(heroTitle), findsOneWidget);
      expect(find.text(heroMessage), findsOneWidget);
      expect(step(1, 'feito'), findsOneWidget);
      expect(step(2, 'disponível'), findsOneWidget);
      expect(find.byIcon(Icons.check), findsOneWidget);
      // Em destaque, o número do passo 2 também é cheio.
      for (final circle in circles(tester)) {
        expect(circle.color, primary);
        expect(circle.border, isNull);
      }
      // O botão continua, contornado; o passo 2 é só o título.
      expect(outlinedButton, findsOneWidget);
      expect(importTitle, findsOneWidget);
      expect(find.text(blocked), findsNothing);
      expect(buttons, findsOneWidget);
      semantics.dispose();
    });
  }

  testWidgets('uma desativada e uma ativa: há conta', (tester) async {
    final semantics = tester.ensureSemantics();
    await pumpHome(
      tester,
      accounts: [
        account(name: 'Antiga', active: false),
        account(),
      ],
    );

    expect(step(1, 'feito'), findsOneWidget);
    expect(find.text(blocked), findsNothing);
    semantics.dispose();
  });

  testWidgets('familiar sem conta: só a mensagem dela, sem checklist', (
    tester,
  ) async {
    await pumpHome(tester, permissions: familiar);

    expect(find.text(familiarMessage), findsOneWidget);
    expect(find.text(heroTitle), findsNothing);
    expect(find.text(heroMessage), findsNothing);
    expect(importTitle, findsNothing);
    expect(buttons, findsNothing);
  });

  testWidgets('familiar com conta: o hero do titular, sem checklist', (
    tester,
  ) async {
    await pumpHome(tester, permissions: familiar, accounts: [account()]);

    expect(find.text(heroTitle), findsOneWidget);
    expect(find.text(heroMessage), findsOneWidget);
    expect(find.text(familiarMessage), findsNothing);
    expect(importTitle, findsNothing);
    expect(buttons, findsNothing);
  });

  testWidgets('com conta, o botão do passo 1 continua levando a Cadastros', (
    tester,
  ) async {
    await pumpHome(tester, accounts: [account()]);

    await tester.tap(outlinedButton);
    await tester.pumpAndSettle();

    expect(currentLocation(tester), '/cadastros');
  });

  testWidgets('volta de Cadastros com a conta criada: passo 1 feito', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final api = await pumpHome(tester);

    await tester.tap(primaryButton);
    await tester.pumpAndSettle();
    await tester.tap(find.text('+ Nova conta'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const Key('account-name')), 'Itaú');
    await tester.ensureVisible(find.text('Salvar'));
    await tester.tap(find.text('Salvar'));
    await tester.pumpAndSettle();
    await tester.tap(find.byIcon(Icons.home_outlined));
    await tester.pumpAndSettle();

    expect(currentLocation(tester), '/');
    expect(step(1, 'feito'), findsOneWidget);
    expect(find.text(blocked), findsNothing);
    // Depois de gravar, as contas foram pedidas de novo.
    expect(
      api.log.skipWhile((entry) => entry != 'POST /api/accounts'),
      contains('GET /api/accounts'),
    );
    semantics.dispose();
  });

  testWidgets('cada visita ao Início e a Cadastros relê as contas', (
    tester,
  ) async {
    var accounts = <Map<String, Object?>>[];
    final api = await pumpHome(tester, list: () async => json(accounts));
    int reads() =>
        api.log.where((entry) => entry == 'GET /api/accounts').length;
    Future<void> visit(IconData icon) async {
      await tester.tap(find.byIcon(icon));
      await tester.pumpAndSettle();
    }

    expect(reads(), 1);

    // Criada fora desta aba: nada foi gravado aqui.
    accounts = [account(name: 'Nubank')];
    await visit(Icons.folder_outlined);
    expect(reads(), 2);
    expect(find.text('Nubank'), findsOneWidget);

    accounts = [];
    await visit(Icons.home_outlined);
    expect(reads(), 3);
    expect(find.text(blocked), findsOneWidget);

    // Da aba Membros as contas não são observadas: uma leitura só na volta.
    await visit(Icons.folder_outlined);
    await tester.tap(find.text('Membros'));
    await tester.pumpAndSettle();
    await visit(Icons.home_outlined);
    expect(reads(), 5);
  });

  testWidgets('a releitura na volta falha: o erro toma o lugar do vazio', (
    tester,
  ) async {
    var online = true;
    await pumpHome(
      tester,
      list: () async => online
          ? json([account()])
          : problem(503, 'urn:pfm:iniciando', 'O app está iniciando.'),
    );
    expect(find.text(heroTitle), findsOneWidget);

    await tester.tap(find.byIcon(Icons.folder_outlined));
    await tester.pumpAndSettle();
    online = false;
    await tester.tap(find.byIcon(Icons.home_outlined));
    await tester.pumpAndSettle();

    expect(find.text('O app está iniciando.'), findsOneWidget);
    expect(find.text('Tentar de novo'), findsOneWidget);
    expect(find.text(heroTitle), findsNothing);
    expect(importTitle, findsNothing);
  });

  testWidgets('relendo as contas na volta, o vazio continua à vista', (
    tester,
  ) async {
    Completer<http.Response>? held;
    final api = await pumpHome(
      tester,
      list: () => held?.future ?? Future.value(json([account()])),
    );
    await tester.tap(find.byIcon(Icons.folder_outlined));
    await tester.pumpAndSettle();

    held = Completer();
    await tester.tap(find.byIcon(Icons.home_outlined));
    await tester.pumpAndSettle();

    // A terceira leitura está sem resposta.
    expect(
      api.log.where((entry) => entry == 'GET /api/accounts'),
      hasLength(3),
    );
    expect(find.text(heroTitle), findsOneWidget);
    expect(importTitle, findsOneWidget);
    expect(find.text('Carregando…'), findsNothing);

    held.complete(json(const <Object>[]));
    await tester.pumpAndSettle();
    expect(find.text(blocked), findsOneWidget);
  });

  testWidgets('lendo as contas: Carregando…, anunciado', (tester) async {
    final semantics = tester.ensureSemantics();
    final response = Completer<http.Response>();
    await pumpHome(tester, list: () => response.future);

    expect(
      tester.getSemantics(find.text('Carregando…')),
      isSemantics(isLiveRegion: true),
    );
    expect(find.text(heroTitle), findsNothing);
    expect(find.text(familiarMessage), findsNothing);

    response.complete(json(const <Object>[]));
    await tester.pumpAndSettle();
    expect(find.text(heroTitle), findsOneWidget);
    semantics.dispose();
  });

  testWidgets('leitura falha: o motivo e Tentar de novo relê', (tester) async {
    final retry = Completer<http.Response>();
    var failed = false;
    final api = await pumpHome(
      tester,
      list: () async {
        if (failed) return retry.future;
        failed = true;
        return problem(503, 'urn:pfm:iniciando', 'O app está iniciando.');
      },
    );

    expect(find.text('O app está iniciando.'), findsOneWidget);
    expect(find.text(heroTitle), findsNothing);

    await tester.tap(find.text('Tentar de novo'));
    await tester.pump();
    await tester.pump();

    // Enquanto a resposta não chega, nem o erro nem o botão.
    expect(find.text('Carregando…'), findsOneWidget);
    expect(find.text('O app está iniciando.'), findsNothing);
    expect(find.text('Tentar de novo'), findsNothing);

    retry.complete(json(const <Object>[]));
    await tester.pumpAndSettle();

    expect(find.text(heroTitle), findsOneWidget);
    expect(api.log, ['GET /api/me', 'GET /api/accounts', 'GET /api/accounts']);
  });

  testWidgets('sem account:read: só o cabeçalho, sem pedir as contas', (
    tester,
  ) async {
    final api = await pumpHome(
      tester,
      permissions: {'account:write', 'insights:read'},
    );

    expect(find.text('Início'), findsOneWidget);
    expect(find.text(heroTitle), findsNothing);
    expect(find.text(familiarMessage), findsNothing);
    expect(buttons, findsNothing);
    expect(find.text('Carregando…'), findsNothing);
    expect(api.log, ['GET /api/me']);
  });

  testWidgets('na largura média, os passos ficam lado a lado, com a seta', (
    tester,
  ) async {
    await pumpHome(tester);
    final first = tester.getTopLeft(find.text(registerHelp));
    final second = tester.getTopLeft(importTitle);

    expect(second.dx, greaterThan(first.dx));
    expect(second.dy, lessThan(first.dy));
    expect(
      tester.widget<Icon>(find.byIcon(Icons.arrow_forward)).semanticLabel,
      isNull,
    );
  });

  testWidgets('largura média com o menu aberto: empilhados', (tester) async {
    useSize(tester, const Size(600, 700));
    await pumpHome(tester);
    expect(find.byIcon(Icons.arrow_forward), findsOneWidget);

    await tester.tap(find.byIcon(Icons.menu));
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(find.byIcon(Icons.arrow_downward), findsOneWidget);
    expect(find.byIcon(Icons.arrow_forward), findsNothing);
  });

  for (final size in const [Size(599, 800), Size(360, 480)]) {
    testWidgets('janela compacta ($size): empilhados, rola sem estourar', (
      tester,
    ) async {
      useSize(tester, size);
      await pumpHome(tester);

      expect(tester.takeException(), isNull);
      expect(
        tester.getTopLeft(importTitle).dy,
        greaterThan(tester.getBottomLeft(primaryButton).dy),
      );
      expect(find.byIcon(Icons.arrow_downward), findsOneWidget);

      await tester.ensureVisible(find.text(blocked));
      await tester.pumpAndSettle();
      expect(
        tester.getRect(find.text(blocked)).bottom,
        lessThanOrEqualTo(size.height),
      );

      await tester.tap(find.byIcon(Icons.menu));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('o contorno da grade nunca cria rolagem', (tester) async {
    await pumpHome(tester);
    final content = tester.getRect(find.byType(Card).first).bottom;
    // Hero e passos cabem, com menos de um espaço de grade de sobra.
    useSize(
      tester,
      Size(800, content + AppSizes.pagePadding.bottom + AppSizes.gap / 2),
    );
    await tester.pumpAndSettle();

    final scrollable = tester.state<ScrollableState>(
      find.descendant(
        of: find.byType(CustomScrollView),
        matching: find.byType(Scrollable),
      ),
    );
    expect(scrollable.position.maxScrollExtent, 0);
    // Numa sobra mínima, nada é pintado.
    expect(outline, paintsNothing);
  });

  for (final (name, size, sides) in const [
    ('duas colunas', Size(800, 900), 4),
    ('um bloco só na largura estreita', Size(599, 1000), 2),
  ]) {
    testWidgets('o contorno da grade é pintado: $name', (tester) async {
      useSize(tester, size);
      await pumpHome(tester);

      expect(outlineSides(), hasLength(sides));
    });
  }

  testWidgets('o título do hero é cabeçalho, lido à parte da mensagem', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pumpHome(tester);

    expect(
      tester.getSemantics(find.text(heroTitle)),
      isSemantics(label: heroTitle, isHeader: true),
    );
    expect(tester.getSemantics(find.text(heroMessage)).label, heroMessage);
    // O número, o estado e os textos do passo são lidos juntos; o botão, à
    // parte.
    expect(
      tester.getSemantics(find.text(registerHelp)).label,
      'Passo 1, disponível\n$register\n$registerHelp',
    );
    expect(
      tester.getSemantics(importTitle).label,
      'Passo 2, indisponível\nImportar\n$blocked',
    );
    expect(tester.getSemantics(primaryButton).label, register);
    semantics.dispose();
  });

  for (final brightness in Brightness.values) {
    for (final (name, permissions, accounts) in [
      ('titular sem conta', titular, <Map<String, Object?>>[]),
      ('titular com conta', titular, [account()]),
      ('familiar sem conta', familiar, <Map<String, Object?>>[]),
      ('familiar com conta', familiar, [account()]),
    ]) {
      testWidgets('$name acessível no tema ${brightness.name}', (tester) async {
        tester.platformDispatcher.platformBrightnessTestValue = brightness;
        addTearDown(tester.platformDispatcher.clearPlatformBrightnessTestValue);
        final semantics = tester.ensureSemantics();
        await pumpHome(tester, permissions: permissions, accounts: accounts);
        expect(
          Theme.of(tester.element(find.byIcon(Icons.menu))).brightness,
          brightness,
        );

        await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
        await expectLater(tester, meetsGuideline(textContrastGuideline));
        semantics.dispose();
      });
    }
  }
}
