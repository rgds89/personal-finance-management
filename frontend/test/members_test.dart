import 'dart:async';
import 'dart:convert';

import 'package:finance_app/shared/focus_ring.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

Map<String, Object?> member(
  int id,
  String name, {
  String type = 'PERSON',
  int sortOrder = 1,
  bool active = true,
  String? login,
}) => {
  'id': id,
  'name': name,
  'type': type,
  'sortOrder': sortOrder,
  'active': active,
  'login': login,
};

http.Response json(Object body, [int status = 200]) => http.Response.bytes(
  utf8.encode(jsonEncode(body)),
  status,
  headers: {'content-type': 'application/json'},
);

/// O backend de mentira de Cadastros: a lista em [members] e o nome do cabeçalho
/// em [memberName]. [write] responde o POST e o PATCH.
class Backend {
  Backend({this.permissions = titular, this.members = const []});

  final Set<String> permissions;
  List<Map<String, Object?>> members;
  String? memberName;
  Future<http.Response> Function(http.Request)? list;
  Future<http.Response> Function(http.Request)? me;
  Future<http.Response> Function(http.Request)? write;

  late final api = FakeApi.handling((request) async {
    if (request.url.path == '/api/me') {
      return me?.call(request) ??
          Future.value(meResponse(memberName, permissions: permissions));
    }
    // A aba de contas, que é a primeira, fica vazia.
    if (request.url.path == '/api/accounts') return json(<Object>[]);
    if (request.method == 'GET') {
      return list?.call(request) ?? Future.value(json(members));
    }
    return write?.call(request) ??
        Future.value(json(member(9, 'Gravado'), 201));
  });

  /// O corpo da única gravação.
  Object? get written =>
      jsonDecode(api.requests.singleWhere((r) => r.method != 'GET').body);
}

/// Vai para a aba Membros, sem esperar o que ela carrega.
Future<void> openTab(WidgetTester tester) async {
  if (find.widgetWithText(Tab, 'Membros').evaluate().isEmpty) return;
  await tester.tap(find.widgetWithText(Tab, 'Membros'));
  await tester.pump();
  await tester.pump(const Duration(seconds: 1));
}

Future<Backend> pumpMembers(WidgetTester tester, Backend backend) async {
  await pumpApp(
    tester,
    location: '/cadastros',
    overrides: [apiOverride(backend.api)],
  );
  await openTab(tester);
  return backend;
}

final dialog = find.byType(AlertDialog);
final nameField = find.byKey(const Key('member-name'));
final orderField = find.byKey(const Key('member-order'));
final loginField = find.byKey(const Key('member-login'));

Future<void> tap(WidgetTester tester, Finder finder) async {
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

Future<void> openNew(WidgetTester tester) =>
    tap(tester, find.text('+ Novo membro'));

Future<void> openEdit(WidgetTester tester) => tap(tester, find.text('Editar'));

Future<void> save(WidgetTester tester) => tap(tester, find.text('Salvar'));

Future<void> chooseType(WidgetTester tester, String label) async {
  await tap(tester, find.byKey(const Key('member-type')));
  await tap(tester, find.text(label).last);
}

Future<void> press(WidgetTester tester, LogicalKeyboardKey key) async {
  await tester.sendKeyEvent(key);
  await tester.pumpAndSettle();
}

/// Tab até o foco cair no controle de [target], que está num `FocusRing`.
Future<void> tabTo(WidgetTester tester, Finder target) async {
  bool focused() {
    final context = FocusManager.instance.primaryFocus?.context;
    return find
        .descendant(
          of: find.ancestor(of: target, matching: find.byType(FocusRing)),
          matching: find.byElementPredicate((element) => element == context),
        )
        .evaluate()
        .isNotEmpty;
  }

  for (var i = 0; i < 20 && !focused(); i++) {
    await press(tester, LogicalKeyboardKey.tab);
  }
  expect(focused(), isTrue, reason: 'o Tab não alcançou $target');
}

void main() {
  group('lista', () {
    testWidgets('nome, tipo, login e "Desativado" em texto', (tester) async {
      await pumpMembers(
        tester,
        Backend(
          members: [
            member(1, 'Ana', login: 'ana'),
            member(2, 'Bia', active: false),
            member(3, 'Lar', type: 'HOUSEHOLD'),
          ],
        ),
      );

      expect(find.text('Ana'), findsOneWidget);
      expect(find.text('Pessoa · Login: ana'), findsOneWidget);
      expect(find.text('Pessoa · Sem login'), findsOneWidget);
      expect(find.text('Casa'), findsOneWidget);
      expect(find.text('Desativado'), findsOneWidget);
      expect(find.text('Editar'), findsNWidgets(3));
    });

    testWidgets('carregando e depois vazia, anunciadas', (tester) async {
      final semantics = tester.ensureSemantics();
      final pending = Completer<http.Response>();
      final backend = Backend()..list = (_) => pending.future;
      await pumpMembers(tester, backend);

      expect(find.text('Carregando…'), findsOneWidget);
      pending.complete(json(<Object>[]));
      await tester.pumpAndSettle();

      expect(find.text('Nenhum membro cadastrado.'), findsOneWidget);
      expect(
        tester.getSemantics(find.text('Nenhum membro cadastrado.')),
        isSemantics(isLiveRegion: true),
      );
      semantics.dispose();
    });

    testWidgets('erro: o detail, uma só chamada, e Tentar de novo', (
      tester,
    ) async {
      var online = false;
      final backend = Backend(members: [member(1, 'Ana')]);
      backend.list = (_) async => online
          ? json(backend.members)
          : problem(503, 'urn:pfm:iniciando', 'O app está iniciando.');
      await pumpMembers(tester, backend);
      await tester.pump(const Duration(minutes: 1));

      expect(find.text('O app está iniciando.'), findsOneWidget);
      expect(backend.api.log, [
        'GET /api/me',
        'GET /api/accounts',
        'GET /api/members',
      ]);

      online = true;
      final pending = Completer<http.Response>();
      backend.list = (_) => pending.future;
      await tap(tester, find.text('Tentar de novo'));

      // Enquanto relê, não há botão para disparar outra chamada.
      expect(find.text('Carregando…'), findsOneWidget);
      expect(find.text('Tentar de novo'), findsNothing);
      pending.complete(json(backend.members));
      await tester.pumpAndSettle();

      expect(find.text('Ana'), findsOneWidget);
      expect(backend.api.log, [
        'GET /api/me',
        'GET /api/accounts',
        'GET /api/members',
        'GET /api/members',
      ]);
    });

    testWidgets('sem member:write, só a leitura', (tester) async {
      await pumpMembers(
        tester,
        Backend(
          permissions: {'member:read', 'account:write'},
          members: [member(1, 'Ana')],
        ),
      );

      expect(find.text('Ana'), findsOneWidget);
      expect(find.text('+ Novo membro'), findsNothing);
      expect(find.text('Editar'), findsNothing);
    });

    testWidgets('familiar: acesso negado e nenhuma chamada a membros', (
      tester,
    ) async {
      final backend = await pumpMembers(tester, Backend(permissions: familiar));

      expect(find.text('Membros'), findsNothing);
      expect(backend.api.log, ['GET /api/me']);
    });
  });

  group('gravar', () {
    testWidgets('membro novo: corpo, snackbar, lista e cabeçalho relidos', (
      tester,
    ) async {
      final backend = Backend();
      backend.write = (_) async {
        backend
          ..members = [member(1, 'Maria', login: 'maria')]
          ..memberName = 'Maria';
        return json(backend.members.single, 201);
      };
      await pumpMembers(tester, backend);
      expect(find.text('maria'), findsOneWidget);

      await openNew(tester);
      expect(find.text('Ativo'), findsNothing);
      await tester.enterText(nameField, ' Maria ');
      await tester.enterText(loginField, ' Maria ');
      await save(tester);

      expect(dialog, findsNothing);
      expect(backend.written, {
        'name': 'Maria',
        'type': 'PERSON',
        'login': 'maria',
      });
      expect(
        find.text('Membro salvo. Acesso liberado para “maria”.'),
        findsOneWidget,
      );
      // O cabeçalho passa a mostrar o nome do membro, sem novo login.
      expect(find.text('maria'), findsNothing);
      expect(find.text('Maria'), findsNWidgets(2));
      expect(backend.api.log, [
        'GET /api/me',
        'GET /api/accounts',
        'GET /api/members',
        'POST /api/members',
        'GET /api/members',
        'GET /api/me',
      ]);
      expect(backend.api.requests[3].headers['X-XSRF-TOKEN'], 'token-1');
    });

    testWidgets('releitura do /api/me que falha mantém a tela', (tester) async {
      var alive = true;
      final backend = Backend();
      backend.me = (_) async => alive
          ? meResponse(null, permissions: titular)
          : http.Response('', 500);
      await pumpMembers(tester, backend);
      alive = false;

      await openNew(tester);
      await tester.enterText(nameField, 'Ana');
      await save(tester);

      expect(find.text('Membros'), findsOneWidget);
      expect(find.text('Entrar'), findsNothing);
    });

    testWidgets('casa não tem campo de login nem o envia', (tester) async {
      final backend = await pumpMembers(tester, Backend());

      await openNew(tester);
      await tester.enterText(nameField, 'Lar');
      await tester.enterText(orderField, '7');
      await tester.enterText(loginField, 'lar');
      await chooseType(tester, 'Casa');
      expect(loginField, findsNothing);
      await save(tester);

      expect(backend.written, {
        'name': 'Lar',
        'type': 'HOUSEHOLD',
        'sortOrder': 7,
      });
      expect(find.text('Membro salvo.'), findsOneWidget);
    });

    testWidgets('edição: só o que mudou', (tester) async {
      final backend = await pumpMembers(
        tester,
        Backend(members: [member(4, 'Ana', login: 'ana')]),
      );

      await openEdit(tester);
      await tester.enterText(nameField, 'Ana Maria');
      await tap(tester, find.text('Ativo'));
      await save(tester);

      expect(backend.written, {'name': 'Ana Maria', 'active': false});
      expect(backend.api.log, contains('PATCH /api/members/4'));
    });

    testWidgets('login apagado retira o acesso', (tester) async {
      final backend = await pumpMembers(
        tester,
        Backend(members: [member(4, 'Ana', login: 'ana')]),
      );

      await openEdit(tester);
      await tester.enterText(loginField, '');
      await save(tester);

      expect(backend.written, {'login': ''});
      expect(
        find.textContaining('vale a partir do próximo login'),
        findsOneWidget,
      );
    });

    testWidgets('sem mudança, ou Cancelar: fecha sem chamar a API', (
      tester,
    ) async {
      final backend = await pumpMembers(
        tester,
        Backend(members: [member(4, 'Ana', login: 'ana')]),
      );

      await openEdit(tester);
      await save(tester);
      expect(dialog, findsNothing);

      await openEdit(tester);
      await tester.enterText(nameField, 'Outra');
      await tap(tester, find.text('Cancelar'));

      expect(dialog, findsNothing);
      expect(backend.api.log, [
        'GET /api/me',
        'GET /api/accounts',
        'GET /api/members',
      ]);
    });

    testWidgets('recusa: o detail no diálogo, que continua preenchido', (
      tester,
    ) async {
      final semantics = tester.ensureSemantics();
      const detail = 'Esse login já é de outro membro.';
      final backend = Backend()
        ..write = (_) async =>
            problem(422, 'urn:pfm:household:login-de-outro-membro', detail);
      await pumpMembers(tester, backend);

      await openNew(tester);
      await tester.enterText(nameField, 'Bia');
      await tester.enterText(loginField, 'ana');
      await save(tester);

      expect(dialog, findsOneWidget);
      expect(find.text(detail), findsOneWidget);
      expect(
        tester.getSemantics(find.text(detail)),
        isSemantics(isLiveRegion: true),
      );
      expect(find.text('Bia'), findsOneWidget);
      expect(find.byType(SnackBar), findsNothing);
      // Nada foi relido.
      expect(backend.api.log, [
        'GET /api/me',
        'GET /api/accounts',
        'GET /api/members',
        'POST /api/members',
      ]);
      semantics.dispose();
    });

    testWidgets('validação: a mensagem no campo', (tester) async {
      final backend = Backend()
        ..write = (_) async => problem(
          400,
          'urn:pfm:validacao',
          'Confira os campos e tente de novo.',
          errors: [
            {'field': 'name', 'message': 'Informe o nome.'},
          ],
        );
      await pumpMembers(tester, backend);

      await openNew(tester);
      await save(tester);

      expect(find.text('Informe o nome.'), findsOneWidget);
      expect(find.text('Confira os campos e tente de novo.'), findsOneWidget);
    });

    testWidgets('salvar duas vezes faz uma só chamada', (tester) async {
      final pending = Completer<http.Response>();
      final backend = Backend()..write = (_) => pending.future;
      await pumpMembers(tester, backend);

      await openNew(tester);
      await tester.enterText(nameField, 'Ana');
      await tester.tap(find.text('Salvar'));
      await tester.pump();
      await tester.tap(find.text('Salvar'));
      // Enquanto grava, o diálogo não fecha.
      await press(tester, LogicalKeyboardKey.escape);
      expect(dialog, findsOneWidget);
      pending.complete(json(member(1, 'Ana'), 201));
      await tester.pumpAndSettle();

      expect(backend.api.log.where((call) => call.startsWith('POST')), [
        'POST /api/members',
      ]);
      expect(dialog, findsNothing);
    });

    testWidgets('401 ao gravar: vai ao login', (tester) async {
      final backend = Backend()..write = (_) async => http.Response('', 401);
      await pumpMembers(tester, backend);

      await openNew(tester);
      await tester.enterText(nameField, 'Ana');
      await save(tester);

      expect(backend.api.navigations, [loginUrl]);
      expect(find.byType(SnackBar), findsNothing);
    });
  });

  testWidgets('só o teclado: abre, preenche e salva, com o anel de foco', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final backend = await pumpMembers(tester, Backend());

    await tabTo(tester, find.text('+ Novo membro'));
    final ring = find.ancestor(
      of: find.text('+ Novo membro'),
      matching: find.byType(FocusRing),
    );
    expect(
      find.descendant(
        of: ring,
        matching: find.byWidgetPredicate(
          (widget) => widget is CustomPaint && widget.foregroundPainter != null,
        ),
      ),
      findsOneWidget,
    );
    await press(tester, LogicalKeyboardKey.enter);
    // O diálogo abre no nome.
    tester.testTextInput.enterText('Ana');
    await tester.pump();
    await tabTo(tester, find.text('Salvar'));
    await press(tester, LogicalKeyboardKey.enter);

    expect(backend.written, {'name': 'Ana', 'type': 'PERSON'});
    expect(dialog, findsNothing);
    semantics.dispose();
  });

  for (final brightness in Brightness.values) {
    testWidgets('lista e diálogo acessíveis no tema ${brightness.name}', (
      tester,
    ) async {
      tester.platformDispatcher.platformBrightnessTestValue = brightness;
      addTearDown(tester.platformDispatcher.clearPlatformBrightnessTestValue);
      final semantics = tester.ensureSemantics();
      Future<void> expectAccessible() async {
        await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
        await expectLater(tester, meetsGuideline(textContrastGuideline));
      }

      await pumpMembers(
        tester,
        Backend(
          members: [
            member(1, 'Ana', login: 'ana'),
            member(2, 'Bia', active: false),
          ],
        ),
      );
      await expectAccessible();
      expect(find.bySemanticsLabel('Editar Ana'), findsOneWidget);
      // Nome, dados e situação num só nó.
      expect(
        find.bySemanticsLabel('Bia\nPessoa · Sem login\nDesativado'),
        findsOneWidget,
      );

      await tap(tester, find.text('Editar').first);
      await expectAccessible();
      expect(
        tester.getSemantics(nameField),
        isSemantics(label: 'Nome', isTextField: true),
      );
      semantics.dispose();
    });
  }
}
