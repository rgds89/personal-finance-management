import 'package:finance_app/core/api/me.dart';
import 'package:finance_app/core/data/me_providers.dart';
import 'package:finance_app/shared/access_denied.dart';
import 'package:finance_app/shared/navigation_rail.dart';
import 'package:flutter/semantics.dart' show SemanticsRole;
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

const denied = 'Você não tem acesso a esta área';

Finder inRail(Finder matching) =>
    find.descendant(of: find.byType(AppNavigationRail), matching: matching);

final toggle = inRail(find.byIcon(Icons.menu));
final collapse = inRail(find.byIcon(Icons.menu_open));
final home = inRail(find.byIcon(Icons.home_outlined));
final upload = inRail(find.byIcon(Icons.upload_file_outlined));
final registry = inRail(find.byIcon(Icons.folder_outlined));
final userMenu = inRail(find.byIcon(Icons.person_outline));

double railWidth(WidgetTester tester) =>
    tester.getSize(find.byType(AppNavigationRail)).width;

void main() {
  testWidgets('menu do titular: Início, Importar, divisor, Cadastros', (
    tester,
  ) async {
    await pumpSignedIn(tester, titular);

    final y = [
      for (final finder in [
        toggle,
        home,
        upload,
        inRail(find.byType(Divider)).first,
        registry,
        inRail(find.byType(Divider)).last,
        userMenu,
      ])
        tester.getCenter(finder).dy,
    ];
    expect(y, orderedEquals([...y]..sort()));
    expect(inRail(find.byType(Divider)), findsNWidgets(2));
    expect(inRail(find.byType(Icon)), findsNWidgets(5));
  });

  testWidgets('menu do familiar: Início e Importar', (tester) async {
    await pumpSignedIn(tester, familiar);

    expect(home, findsOneWidget);
    expect(upload, findsOneWidget);
    expect(registry, findsNothing);
    // Um único divisor, o do menu do usuário.
    expect(inRail(find.byType(Divider)), findsOneWidget);
    expect(userMenu, findsOneWidget);
    expect(inRail(find.byType(Icon)), findsNWidgets(4));
  });

  for (final permission in [
    'account:write',
    'member:write',
    'category:write',
    'counterparty:write',
    'debt:write',
  ]) {
    testWidgets('só $permission: Cadastros aparece e abre', (tester) async {
      await pumpSignedIn(tester, {permission});

      await tester.tap(registry);
      await tester.pumpAndSettle();

      expect(currentLocation(tester), '/cadastros');
      expect(find.text('Cadastros'), findsOneWidget);
      expect(find.byType(AccessDenied), findsNothing);
    });
  }

  for (final location in ['/cadastros', '/configuracoes']) {
    testWidgets('familiar em $location: Acesso negado, com volta', (
      tester,
    ) async {
      await pumpSignedIn(tester, familiar, location: location);

      expect(find.text(denied), findsOneWidget);
      expect(currentLocation(tester), location);

      await tester.tap(find.text('Ir para o Início'));
      await tester.pumpAndSettle();

      expect(currentLocation(tester), '/');
      expect(find.text(denied), findsNothing);
      expect(find.text('Início'), findsOneWidget);
    });

    testWidgets('titular em $location: entra', (tester) async {
      await pumpSignedIn(tester, titular, location: location);

      expect(find.text(denied), findsNothing);
      expect(currentLocation(tester), location);
    });
  }

  testWidgets('Configurações não tem item no menu', (tester) async {
    await pumpSignedIn(tester, titular, location: '/configuracoes');

    expect(find.text('Configurações'), findsOneWidget);
    await tester.tap(toggle);
    await tester.pumpAndSettle();
    expect(inRail(find.text('Configurações')), findsNothing);
  });

  testWidgets('rota desconhecida vai para o Início', (tester) async {
    await pumpSignedIn(tester, familiar, location: '/xyz');

    expect(currentLocation(tester), '/');
    expect(find.text('Início'), findsOneWidget);
  });

  testWidgets('o primeiro item expande e recolhe o menu', (tester) async {
    await pumpSignedIn(tester, titular);
    expect(railWidth(tester), 80);
    expect(inRail(find.text('Início')), findsNothing);

    await tester.tap(toggle);
    await tester.pumpAndSettle();
    expect(railWidth(tester), 360);
    expect(inRail(find.text('Início')), findsOneWidget);
    expect(inRail(find.text('Cadastros')), findsOneWidget);

    // Navegar mantém o menu como estava.
    await tester.tap(registry);
    await tester.pumpAndSettle();
    expect(currentLocation(tester), '/cadastros');
    expect(railWidth(tester), 360);

    await tester.tap(collapse);
    await tester.pumpAndSettle();
    expect(railWidth(tester), 80);
    expect(inRail(find.byType(Text)), findsNothing);
  });

  testWidgets('menu expandido cabe na largura compacta', (tester) async {
    tester.view.physicalSize = const Size(599, 600);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await pumpSignedIn(tester, familiar, location: '/cadastros');

    await tester.tap(toggle);
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(railWidth(tester), 360);
  });

  testWidgets('o usuário fica à direita do cabeçalho', (tester) async {
    await pumpSignedIn(tester, titular);

    expect(tester.getRect(find.text('Maria Silva')).right, 800 - 28);
  });

  testWidgets('cabeçalho com título e nome longo cabe na largura compacta', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(599, 600);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await pumpApp(
      tester,
      location: '/configuracoes',
      overrides: [
        meProvider.overrideWith(
          (ref) async => Me(username: 'm' * 80, permissions: titular),
        ),
      ],
    );

    await tester.tap(toggle);
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
  });

  testWidgets('o menu e a tela são regiões de navegação e de conteúdo', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pumpSignedIn(tester, titular);

    for (final role in [SemanticsRole.navigation, SemanticsRole.main]) {
      expect(
        find.semantics.byPredicate((node) => node.role == role),
        findsOne,
        reason: '$role',
      );
    }
    semantics.dispose();
  });

  testWidgets('o título da tela é cabeçalho e só o nome do usuário é lido', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pumpSignedIn(tester, titular);

    expect(
      tester.getSemantics(find.text('Início')),
      isSemantics(label: 'Início', isHeader: true),
    );
    // A inicial do avatar não entra na leitura, nem sozinha nem junto do nome.
    expect(find.semantics.byLabel('M'), findsNothing);
    expect(tester.getSemantics(find.text('Maria Silva')).label, 'Maria Silva');
    semantics.dispose();
  });

  testWidgets('o aviso de Acesso negado é cabeçalho', (tester) async {
    final semantics = tester.ensureSemantics();
    await pumpSignedIn(tester, familiar, location: '/cadastros');

    expect(
      tester.getSemantics(find.text(denied)),
      isSemantics(label: denied, isHeader: true),
    );
    semantics.dispose();
  });

  testWidgets('o item da rota atual é o marcado', (tester) async {
    final semantics = tester.ensureSemantics();
    await pumpSignedIn(tester, titular, location: '/cadastros');

    expect(
      tester.getSemantics(registry),
      isSemantics(label: 'Cadastros', isButton: true, isSelected: true),
    );
    expect(
      tester.getSemantics(home),
      isSemantics(label: 'Início', isButton: true, isSelected: false),
    );
    expect(
      tester.getSemantics(toggle),
      isSemantics(label: 'Expandir menu', isExpanded: false),
    );
    semantics.dispose();
  });
}
