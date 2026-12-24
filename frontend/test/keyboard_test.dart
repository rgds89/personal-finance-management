import 'package:finance_app/core/theme/app_theme.dart';
import 'package:finance_app/core/theme/tokens.dart';
import 'package:finance_app/shared/focus_ring.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

Future<void> press(WidgetTester tester, LogicalKeyboardKey key) async {
  await tester.sendKeyEvent(key);
  await tester.pumpAndSettle();
}

/// O foco está em [target], e o anel em cobre é o único desenhado, em volta
/// dele.
void expectFocused(WidgetTester tester, Finder target) {
  expect(tester.getSemantics(target), isSemantics(isFocused: true));

  // O único anel desenhado está num FocusRing que envolve o alvo.
  final rings = find.descendant(
    of: find.byType(FocusRing),
    matching: find.byWidgetPredicate(
      (widget) => widget is CustomPaint && widget.foregroundPainter != null,
    ),
  );
  expect(rings, findsOneWidget);
  final ring = find.ancestor(of: rings, matching: find.byType(FocusRing));
  expect(find.descendant(of: ring, matching: target), findsOneWidget);
  expect(
    tester.renderObject(rings),
    paints..rrect(
      color: buildTheme(Brightness.light).colorScheme.tertiary,
      strokeWidth: 3,
    ),
  );
}

void main() {
  testWidgets('só o teclado: menu na ordem de leitura, depois a tela', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pumpSignedIn(tester, titular, location: '/configuracoes');
    final toggle = find.byIcon(Icons.menu);
    final home = find.byIcon(Icons.home_outlined);
    final upload = find.byIcon(Icons.upload_file_outlined);
    final registry = find.byIcon(Icons.folder_outlined);
    final step = find.widgetWithText(
      FilledButton,
      'Cadastrar contas e cartões',
    );

    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, toggle);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, home);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, upload);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, registry);

    await press(tester, LogicalKeyboardKey.enter);
    expect(currentLocation(tester), '/cadastros');
    // O foco continua no item acionado.
    expectFocused(tester, registry);

    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.byIcon(Icons.person_outline));
    // Terminado o menu, as abas e a ação da tela de Cadastros, e de volta ao
    // começo.
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.text('Contas e cartões'));
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.text('Membros'));
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.text('+ Nova conta'));
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, toggle);
    await press(tester, LogicalKeyboardKey.enter);
    expect(find.text('Início'), findsOneWidget);
    await press(tester, LogicalKeyboardKey.tab);
    await press(tester, LogicalKeyboardKey.enter);
    expect(currentLocation(tester), '/');

    // Do Início: Importar, Cadastros, o menu do usuário no rodapé, o botão do passo 1
    // e, dando a volta, o item de recolher.
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, upload);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, registry);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.byIcon(Icons.person_outline));
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, step);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.byIcon(Icons.menu_open));
    await press(tester, LogicalKeyboardKey.enter);
    expect(find.byIcon(Icons.menu), findsOneWidget);
    semantics.dispose();
  });

  testWidgets('Início: o Tab chega ao passo 1 e Enter abre Cadastros', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pumpSignedIn(tester, titular);

    // Recolher, Início, Importar, Cadastros e o menu do usuário, antes da tela.
    for (var i = 0; i < 6; i++) {
      await press(tester, LogicalKeyboardKey.tab);
    }
    expectFocused(
      tester,
      find.widgetWithText(FilledButton, 'Cadastrar contas e cartões'),
    );

    await press(tester, LogicalKeyboardKey.enter);
    expect(currentLocation(tester), '/cadastros');
    semantics.dispose();
  });

  testWidgets('Acesso negado: o Tab sai do menu e Enter volta ao Início', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pumpSignedIn(tester, familiar, location: '/cadastros');

    await press(tester, LogicalKeyboardKey.tab);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.byIcon(Icons.home_outlined));
    // Importar, o menu do usuário e a volta ao Início.
    for (var i = 0; i < 3; i++) {
      await press(tester, LogicalKeyboardKey.tab);
    }
    expectFocused(tester, find.text('Ir para o Início'));

    await press(tester, LogicalKeyboardKey.enter);
    expect(currentLocation(tester), '/');
    semantics.dispose();
  });

  testWidgets('falha de entrada: Entrar pelo teclado', (tester) async {
    final semantics = tester.ensureSemantics();
    final api = FakeApi();
    await pumpApp(
      tester,
      location: '/?login-erro=x',
      overrides: [apiOverride(api)],
    );

    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.text('Entrar'));
    await press(tester, LogicalKeyboardKey.enter);

    expect(api.navigations, [loginUrl]);
    semantics.dispose();
  });

  testWidgets('menu do usuário: Enter abre em Sair, Esc devolve o foco', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final api = FakeApi.handling(
      (request) async => request.url.path == '/api/me'
          ? meResponse(null)
          : http.Response('', 204),
    );
    await pumpApp(tester, overrides: [apiOverride(api)]);
    final userMenu = find.byIcon(Icons.person_outline);

    for (var i = 0; i < 3; i++) {
      await press(tester, LogicalKeyboardKey.tab);
    }
    expectFocused(tester, userMenu);
    void expectOpen(bool open) => expect(
      tester.getSemantics(userMenu),
      isSemantics(label: 'Menu do usuário', isExpanded: open),
    );
    expectOpen(false);

    await press(tester, LogicalKeyboardKey.enter);
    expectOpen(true);
    expectFocused(tester, find.text('Sair'));

    // O anel é desenhado fora do item: o painel do menu não pode cortá-lo.
    Rect rectOf(Type type) => tester.getRect(
      find
          .ancestor(
            of: find.byType(MenuItemButton),
            matching: find.byType(type),
          )
          .first,
    );
    final ring = rectOf(FocusRing).inflate(AppFocus.offset + AppFocus.width);
    final panel = rectOf(Material);
    expect(panel.expandToInclude(ring), panel);

    await press(tester, LogicalKeyboardKey.escape);
    expect(find.text('Sair'), findsNothing);
    expectOpen(false);
    expectFocused(tester, userMenu);

    // Com o mouse, o mesmo item abre e fecha.
    for (final open in [true, false]) {
      await tester.tap(userMenu);
      await tester.pumpAndSettle();
      expectOpen(open);
    }
    expect(find.text('Sair'), findsNothing);

    await press(tester, LogicalKeyboardKey.enter);
    await press(tester, LogicalKeyboardKey.enter);
    expect(api.log, ['GET /api/me', 'POST /api/logout']);
    semantics.dispose();
  });

  testWidgets('aviso de sessão: Continuar já focado, e Enter renova', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final api = FakeApi(() async => meResponse(null));
    await pumpApp(tester, overrides: [apiOverride(api)]);
    // Com o foco no menu, como quem estava usando o teclado.
    await press(tester, LogicalKeyboardKey.tab);
    await tester.pump(const Duration(minutes: 28));
    await tester.pumpAndSettle();

    expectFocused(tester, find.text('Continuar'));
    await press(tester, LogicalKeyboardKey.enter);

    expect(find.byType(AlertDialog), findsNothing);
    expect(api.requests, hasLength(2));
    semantics.dispose();
  });
}
