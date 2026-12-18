import 'package:finance_app/core/theme/app_theme.dart';
import 'package:finance_app/shared/focus_ring.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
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
    final registry = find.byIcon(Icons.folder_outlined);

    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, toggle);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, home);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, registry);

    await press(tester, LogicalKeyboardKey.enter);
    expect(currentLocation(tester), '/cadastros');
    // O foco continua no item acionado.
    expectFocused(tester, registry);

    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, toggle);
    await press(tester, LogicalKeyboardKey.enter);
    expect(find.text('Início'), findsOneWidget);
    await press(tester, LogicalKeyboardKey.tab);
    await press(tester, LogicalKeyboardKey.enter);
    expect(currentLocation(tester), '/');

    // Do Início: Cadastros e, dando a volta, o item de recolher.
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, registry);
    await press(tester, LogicalKeyboardKey.tab);
    expectFocused(tester, find.byIcon(Icons.menu_open));
    await press(tester, LogicalKeyboardKey.enter);
    expect(find.byIcon(Icons.menu), findsOneWidget);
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
    await press(tester, LogicalKeyboardKey.tab);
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
}
