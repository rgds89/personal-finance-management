import 'dart:async';
import 'dart:convert';

import 'package:finance_app/shared/focus_ring.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

Map<String, Object?> account(
  int id,
  String name, {
  String type = 'CHECKING',
  int version = 0,
  bool active = true,
  String openingBalance = '0.00',
  Map<String, Object?> extra = const {},
}) => {
  'id': id,
  'name': name,
  'type': type,
  'institution': null,
  'holderMemberId': null,
  'externalRef': null,
  'openingBalance': openingBalance,
  'openingBalanceDate': null,
  'emergencyReserve': false,
  'closingDay': null,
  'dueDay': null,
  'creditLimit': null,
  'paymentAccountId': null,
  'importFormats': <String>[],
  'cards': <Object>[],
  'active': active,
  'version': version,
  ...extra,
};

/// Um cartão de crédito com um plástico.
Map<String, Object?> creditCard() => account(
  2,
  'Cartão C6',
  type: 'CREDIT_CARD',
  version: 3,
  openingBalance: '-50.00',
  extra: {
    'institution': 'C6',
    'holderMemberId': 7,
    'openingBalanceDate': '2026-12-01',
    'closingDay': 2,
    'dueDay': 10,
    'creditLimit': '5000.00',
    'paymentAccountId': 1,
    'importFormats': ['C6_CARD_PDF'],
    'cards': [
      {'id': 11, 'lastDigits': '1234', 'memberId': 7, 'label': 'Físico'},
    ],
  },
);

const members = [
  {
    'id': 7,
    'name': 'Ana',
    'type': 'PERSON',
    'sortOrder': 1,
    'active': true,
    'login': null,
  },
  {
    'id': 8,
    'name': 'Bia',
    'type': 'PERSON',
    'sortOrder': 2,
    'active': false,
    'login': null,
  },
];

http.Response json(Object body, [int status = 200]) => http.Response.bytes(
  utf8.encode(jsonEncode(body)),
  status,
  headers: {'content-type': 'application/json'},
);

http.Response conflict() =>
    problem(409, 'urn:pfm:conflito', 'Os dados mudaram; recarregue a tela.');

/// O backend de mentira de Cadastros: as contas em [accounts]. [write] responde
/// o POST e o PATCH.
class Backend {
  Backend({this.permissions = titular, this.accounts = const []});

  final Set<String> permissions;
  List<Map<String, Object?>> accounts;
  Future<http.Response> Function(http.Request)? list;
  Future<http.Response> Function(http.Request)? write;

  late final api = FakeApi.handling((request) async {
    if (request.url.path == '/api/me') {
      return meResponse(null, permissions: permissions);
    }
    if (request.url.path == '/api/members') return json(members);
    if (request.method == 'GET') {
      return list?.call(request) ?? Future.value(json(accounts));
    }
    return write?.call(request) ??
        Future.value(json(account(9, 'Gravada'), 201));
  });

  Iterable<http.Request> get writes =>
      api.requests.where((request) => request.method != 'GET');

  /// O corpo da única gravação.
  Object? get written => jsonDecode(writes.single.body);
}

Future<Backend> pumpAccounts(WidgetTester tester, Backend backend) async {
  await pumpApp(
    tester,
    location: '/cadastros',
    overrides: [apiOverride(backend.api)],
  );
  return backend;
}

final dialog = find.byType(AlertDialog);
final nameField = find.byKey(const Key('account-name'));
final openingField = find.byKey(const Key('account-openingBalance'));
final dateField = find.byKey(const Key('account-openingBalanceDate'));

Finder byKey(String key) => find.byKey(Key(key));

Future<void> tap(WidgetTester tester, Finder finder) async {
  await tester.ensureVisible(finder);
  await tester.pumpAndSettle();
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

Future<void> openNew(WidgetTester tester) =>
    tap(tester, find.text('+ Nova conta'));

Future<void> openEdit(WidgetTester tester, [String name = 'Cartão C6']) async {
  final semantics = tester.ensureSemantics();
  await tap(tester, find.bySemanticsLabel('Editar $name'));
  semantics.dispose();
}

Future<void> save(WidgetTester tester) => tap(tester, find.text('Salvar'));

Future<void> choose(WidgetTester tester, String key, String label) async {
  await tap(tester, byKey(key));
  await tap(tester, find.text(label).last);
}

Future<void> enter(WidgetTester tester, Finder field, String text) async {
  await tester.ensureVisible(field);
  await tester.enterText(field, text);
  // O campo focado ainda se traz para a vista no próximo quadro.
  await tester.pumpAndSettle();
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
          of: find.ancestor(of: target, matching: find.byType(FocusRing)).first,
          matching: find.byElementPredicate((element) => element == context),
        )
        .evaluate()
        .isNotEmpty;
  }

  for (var i = 0; i < 30 && !focused(); i++) {
    await press(tester, LogicalKeyboardKey.tab);
  }
  expect(focused(), isTrue, reason: 'o Tab não alcançou $target');
}

void main() {
  group('lista', () {
    testWidgets('dados de cada conta e "Desativada" em texto', (tester) async {
      await pumpAccounts(
        tester,
        Backend(
          accounts: [
            account(
              1,
              'Itaú',
              extra: {
                'institution': 'Itaú',
                'externalRef': '1234/5',
                'importFormats': ['ITAU_CHECKING_PDF', 'ITAU_CHECKING_OFX'],
              },
            ),
            creditCard(),
            account(3, 'Carteira', type: 'CASH', active: false),
            account(
              4,
              'Reserva',
              type: 'INVESTMENT',
              openingBalance: '1000.00',
              extra: {'emergencyReserve': true},
            ),
          ],
        ),
      );

      for (final text in [
        'Conta corrente · Itaú · Agência e conta 1234/5 · '
            'Extrato Itaú em PDF, Extrato Itaú em OFX',
        'Cartão de crédito · C6 · Finais 1234 · Fecha dia 2 · Vence dia 10 · '
            'Limite R\$ 5.000,00 · Saldo inicial −R\$ 50,00 em 01/12/2026 · '
            'Fatura C6 em PDF',
        'Dinheiro vivo',
        'Aplicação · Reserva de emergência · Saldo inicial R\$ 1.000,00',
        'Desativada',
      ]) {
        expect(find.text(text), findsOneWidget, reason: text);
      }
      expect(find.text('Editar'), findsNWidgets(4));
    });

    testWidgets('carregando e depois vazia', (tester) async {
      final pending = Completer<http.Response>();
      final backend = Backend()..list = (_) => pending.future;
      await pumpAccounts(tester, backend);

      expect(find.text('Carregando…'), findsOneWidget);
      pending.complete(json(<Object>[]));
      await tester.pumpAndSettle();

      expect(find.text('Nenhuma conta cadastrada.'), findsOneWidget);
    });

    testWidgets('erro: o detail, uma só chamada, e Tentar de novo', (
      tester,
    ) async {
      var online = false;
      final backend = Backend(accounts: [account(1, 'Itaú')]);
      backend.list = (_) async => online
          ? json(backend.accounts)
          : problem(503, 'urn:pfm:iniciando', 'O app está iniciando.');
      await pumpAccounts(tester, backend);
      await tester.pump(const Duration(minutes: 1));

      expect(find.text('O app está iniciando.'), findsOneWidget);
      expect(backend.api.log, ['GET /api/me', 'GET /api/accounts']);

      online = true;
      await tap(tester, find.text('Tentar de novo'));
      expect(find.text('Itaú'), findsOneWidget);
    });

    testWidgets('sem account:write, só a leitura', (tester) async {
      await pumpAccounts(
        tester,
        Backend(
          permissions: {'account:read', 'member:write'},
          accounts: [account(1, 'Itaú')],
        ),
      );

      expect(find.text('Itaú'), findsOneWidget);
      expect(find.text('+ Nova conta'), findsNothing);
      expect(find.text('Editar'), findsNothing);
    });

    testWidgets('familiar: acesso negado e nenhuma chamada a contas', (
      tester,
    ) async {
      final backend = await pumpAccounts(
        tester,
        Backend(permissions: familiar),
      );

      expect(find.text('Contas e cartões'), findsNothing);
      expect(backend.api.log, ['GET /api/me']);
    });
  });

  group('conta nova', () {
    testWidgets('corrente com os dois formatos e saldo de abertura', (
      tester,
    ) async {
      final backend = Backend();
      backend.write = (_) async {
        backend.accounts = [account(1, 'Itaú')];
        return json(backend.accounts.single, 201);
      };
      await pumpAccounts(tester, backend);

      await openNew(tester);
      expect(find.text('Ativa'), findsNothing);
      await enter(tester, nameField, ' Itaú ');
      await enter(tester, byKey('account-externalRef'), ' 1234/5 ');
      await tap(tester, find.text('Extrato Itaú em PDF'));
      await tap(tester, find.text('Extrato Itaú em OFX'));
      await enter(tester, openingField, '-1.234,5');
      await enter(tester, dateField, '01/12/2026');
      await save(tester);

      expect(dialog, findsNothing);
      expect(backend.written, {
        'name': 'Itaú',
        'type': 'CHECKING',
        'externalRef': '1234/5',
        'openingBalance': '-1234.50',
        'openingBalanceDate': '2026-12-01',
        'importFormats': ['ITAU_CHECKING_PDF', 'ITAU_CHECKING_OFX'],
      });
      expect(find.text('Conta salva.'), findsOneWidget);
      // A lista foi relida.
      expect(find.text('Itaú'), findsOneWidget);
      expect(
        backend.api.log.where((call) => call == 'GET /api/accounts'),
        hasLength(2),
      );
    });

    testWidgets('cartão com plásticos, portador ativo e conta pagadora', (
      tester,
    ) async {
      final backend = await pumpAccounts(
        tester,
        Backend(
          accounts: [
            account(1, 'Itaú'),
            account(3, 'Velha', active: false),
            account(4, 'Carteira', type: 'CASH'),
          ],
        ),
      );

      await openNew(tester);
      await enter(tester, nameField, 'C6');
      await tap(tester, find.text('Extrato Itaú em PDF'));
      await choose(tester, 'account-type', 'Cartão de crédito');
      expect(byKey('account-externalRef'), findsNothing);
      await choose(tester, 'account-format', 'Fatura C6 em PDF');
      await enter(tester, byKey('account-closingDay'), '2');
      await enter(tester, byKey('account-dueDay'), '10');
      await enter(tester, byKey('account-creditLimit'), '5.000');

      // Só contas correntes ativas pagam a fatura.
      await tap(tester, byKey('account-payment'));
      expect(find.text('Velha'), findsOneWidget);
      expect(find.text('Carteira'), findsOneWidget);
      await tap(tester, find.text('Itaú').last);

      await tap(tester, find.text('+ Cartão'));
      await enter(tester, byKey('card-digits-0'), '1234');
      await tap(tester, byKey('card-member-0'));
      // O membro desativado não está nas opções.
      expect(find.text('Bia'), findsNothing);
      await tap(tester, find.text('Ana').last);
      await enter(tester, byKey('card-label-0'), ' Virtual ');
      await save(tester);

      expect(backend.written, {
        'name': 'C6',
        'type': 'CREDIT_CARD',
        'closingDay': 2,
        'dueDay': 10,
        'creditLimit': '5000.00',
        'paymentAccountId': 1,
        'importFormats': ['C6_CARD_PDF'],
        'cards': [
          {'lastDigits': '1234', 'memberId': 7, 'label': 'Virtual'},
        ],
      });
    });

    testWidgets('dinheiro vivo e reserva só com o que é deles', (tester) async {
      final backend = await pumpAccounts(tester, Backend());

      await openNew(tester);
      await choose(tester, 'account-type', 'Dinheiro vivo');
      for (final key in ['institution', 'externalRef', 'closingDay']) {
        expect(byKey('account-$key'), findsNothing, reason: key);
      }
      expect(find.text('Extrato Itaú em PDF'), findsNothing);
      await choose(tester, 'account-type', 'Aplicação');
      await enter(tester, nameField, 'Reserva');
      await tap(tester, find.text('Reserva de emergência'));
      await save(tester);

      expect(backend.written, {
        'name': 'Reserva',
        'type': 'INVESTMENT',
        'emergencyReserve': true,
      });
    });

    testWidgets('valor e data inválidos não vão ao backend', (tester) async {
      final backend = await pumpAccounts(tester, Backend());

      await openNew(tester);
      await enter(tester, nameField, 'Itaú');
      await enter(tester, openingField, '1,234');
      await enter(tester, dateField, '31/02/2026');
      await save(tester);

      expect(find.text('Informe um valor como 1.234,56.'), findsOneWidget);
      expect(find.text('Use uma data como 31/12/2026.'), findsOneWidget);
      expect(backend.writes, isEmpty);
    });

    testWidgets('saldo sem data não vai ao backend', (tester) async {
      final backend = await pumpAccounts(tester, Backend());

      await openNew(tester);
      await enter(tester, nameField, 'Carteira');
      await enter(tester, openingField, '-10,00');
      await save(tester);

      expect(find.text('Informe a data do saldo inicial.'), findsOneWidget);
      expect(backend.writes, isEmpty);

      await enter(tester, openingField, '0,00');
      await save(tester);

      expect(backend.written, {'name': 'Carteira', 'type': 'CHECKING'});
    });

    testWidgets('salvar duas vezes faz uma só chamada', (tester) async {
      final pending = Completer<http.Response>();
      final backend = await pumpAccounts(
        tester,
        Backend()..write = (_) => pending.future,
      );

      await openNew(tester);
      await enter(tester, nameField, 'Itaú');
      await tester.tap(find.text('Salvar'));
      await tester.pump();
      await tester.tap(find.text('Salvar'));
      // O Enter num campo não passa pelo botão desabilitado.
      await tester.showKeyboard(nameField);
      await tester.testTextInput.receiveAction(TextInputAction.done);
      // Enquanto grava, o diálogo não fecha.
      await press(tester, LogicalKeyboardKey.escape);
      expect(dialog, findsOneWidget);
      pending.complete(json(account(9, 'Itaú'), 201));
      await tester.pumpAndSettle();

      expect(backend.writes, hasLength(1));
      expect(dialog, findsNothing);
    });

    testWidgets('validação do backend no campo do cartão', (tester) async {
      final backend = Backend()
        ..write = (_) async => problem(
          400,
          'urn:pfm:validacao',
          'Confira os campos e tente de novo.',
          errors: [
            {
              'field': 'cards[0].lastDigits',
              'message': 'Informe os 4 últimos dígitos.',
            },
          ],
        );
      await pumpAccounts(tester, backend);

      await openNew(tester);
      await choose(tester, 'account-type', 'Cartão de crédito');
      await tap(tester, find.text('+ Cartão'));
      await save(tester);

      expect(find.text('Informe os 4 últimos dígitos.'), findsOneWidget);
      expect(dialog, findsOneWidget);
    });
  });

  group('edição', () {
    Backend backendWithCard() =>
        Backend(accounts: [account(1, 'Itaú'), creditCard()]);

    testWidgets('o formulário traz o gravado e sem mudança não grava', (
      tester,
    ) async {
      final backend = await pumpAccounts(tester, backendWithCard());

      await openEdit(tester);
      for (final text in [
        'O tipo não muda depois de criada.',
        '-50,00',
        '01/12/2026',
        '5000,00',
        '1234',
        'Físico',
        'Fatura C6 em PDF',
      ]) {
        expect(find.text(text), findsOneWidget, reason: text);
      }
      await save(tester);

      expect(dialog, findsNothing);
      expect(backend.writes, isEmpty);
    });

    testWidgets('só o que mudou, com a versão; apagado vai como null', (
      tester,
    ) async {
      final backend = await pumpAccounts(tester, backendWithCard());

      await openEdit(tester);
      await enter(tester, byKey('account-institution'), '');
      await enter(tester, openingField, '');
      await enter(tester, byKey('account-creditLimit'), '');
      await choose(tester, 'account-holder', 'Ninguém');
      await tap(tester, find.text('Ativa'));
      await save(tester);

      expect(backend.written, {
        'institution': null,
        'holderMemberId': null,
        'openingBalance': '0.00',
        'creditLimit': null,
        'active': false,
        'version': 3,
      });
      expect(backend.api.log, contains('PATCH /api/accounts/2'));
    });

    testWidgets('remover um cartão manda a lista sem ele', (tester) async {
      final backend = await pumpAccounts(tester, backendWithCard());

      await openEdit(tester);
      final semantics = tester.ensureSemantics();
      await tap(tester, find.byTooltip('Remover cartão 1'));
      semantics.dispose();
      await save(tester);

      expect(backend.written, {'cards': <Object>[], 'version': 3});
    });

    testWidgets('remover o primeiro de dois cartões mantém o segundo', (
      tester,
    ) async {
      final backend = await pumpAccounts(
        tester,
        Backend(
          accounts: [
            account(1, 'Itaú'),
            {
              ...creditCard(),
              'cards': [
                {'id': 11, 'lastDigits': '1234', 'memberId': 7, 'label': 'A'},
                {
                  'id': 12,
                  'lastDigits': '5678',
                  'memberId': null,
                  'label': 'B',
                },
              ],
            },
          ],
        ),
      );

      await openEdit(tester);
      final semantics = tester.ensureSemantics();
      await tap(tester, find.byTooltip('Remover cartão 1'));
      semantics.dispose();
      await save(tester);

      expect(backend.written, {
        'cards': [
          {'id': 12, 'lastDigits': '5678', 'memberId': null, 'label': 'B'},
        ],
        'version': 3,
      });
    });

    testWidgets('limite inválido não apaga o gravado', (tester) async {
      final backend = await pumpAccounts(tester, backendWithCard());

      await openEdit(tester);
      for (final text in ['abc', '-10,00']) {
        await enter(tester, byKey('account-creditLimit'), text);
        await save(tester);

        expect(
          find.text('Informe um valor como 1.234,56.'),
          findsOneWidget,
          reason: text,
        );
      }
      expect(backend.writes, isEmpty);
    });

    testWidgets('dias, cartão, formato e conta pagadora vão no PATCH', (
      tester,
    ) async {
      final backend = await pumpAccounts(
        tester,
        Backend(
          accounts: [account(1, 'Itaú'), creditCard(), account(3, 'Nubank')],
        ),
      );

      await openEdit(tester);
      await choose(tester, 'account-format', 'Fatura Itaú em PDF');
      await enter(tester, byKey('account-closingDay'), '5');
      await enter(tester, byKey('account-dueDay'), '15');
      await choose(tester, 'account-payment', 'Nubank');
      await enter(tester, byKey('card-digits-0'), '9999');
      await choose(tester, 'card-member-0', 'Ninguém');
      await enter(tester, byKey('card-label-0'), 'Virtual');
      await save(tester);

      expect(backend.written, {
        'closingDay': 5,
        'dueDay': 15,
        'paymentAccountId': 3,
        'cards': [
          {
            'id': 11,
            'lastDigits': '9999',
            'memberId': null,
            'label': 'Virtual',
          },
        ],
        'importFormats': ['ITAU_CARD_PDF'],
        'version': 3,
      });
    });

    testWidgets('marcar outro formato na conta corrente vai no PATCH', (
      tester,
    ) async {
      final backend = await pumpAccounts(
        tester,
        Backend(
          accounts: [
            account(
              1,
              'Itaú',
              extra: {
                'importFormats': ['ITAU_CHECKING_PDF'],
              },
            ),
          ],
        ),
      );

      await openEdit(tester, 'Itaú');
      await tap(tester, find.text('Extrato Itaú em OFX'));
      await save(tester);

      expect(backend.written, {
        'importFormats': ['ITAU_CHECKING_PDF', 'ITAU_CHECKING_OFX'],
        'version': 0,
      });
    });

    testWidgets('titular, portador e pagadora desativados seguem à vista', (
      tester,
    ) async {
      final backend = await pumpAccounts(
        tester,
        Backend(
          accounts: [
            account(3, 'Velha', active: false),
            {
              ...creditCard(),
              'holderMemberId': 8,
              'paymentAccountId': 3,
              'cards': [
                {'id': 11, 'lastDigits': '1234', 'memberId': 8, 'label': null},
              ],
            },
          ],
        ),
      );

      await openEdit(tester);

      expect(
        find.descendant(of: dialog, matching: find.text('Bia')),
        findsNWidgets(2),
      );
      expect(
        find.descendant(of: dialog, matching: find.text('Velha')),
        findsOneWidget,
      );
      expect(find.text('Carregando…'), findsNothing);
      await save(tester);
      expect(backend.writes, isEmpty);
    });

    testWidgets('recusa: o detail no diálogo, sem Recarregar', (tester) async {
      const detail = 'Há importações nesta conta.';
      final backend = backendWithCard()
        ..write = (_) async =>
            problem(422, 'urn:pfm:accounts:mudanca-recusada', detail);
      await pumpAccounts(tester, backend);

      await openEdit(tester);
      await enter(tester, nameField, 'Outro');
      await save(tester);

      expect(find.text(detail), findsOneWidget);
      expect(find.text('Recarregar'), findsNothing);
      expect(find.text('Outro'), findsOneWidget);
    });

    testWidgets('409 de nome repetido não oferece Recarregar', (tester) async {
      final backend = backendWithCard()
        ..write = (_) async => problem(
          409,
          'urn:pfm:accounts:nome-repetido',
          'Já existe uma conta com esse nome.',
        );
      await pumpAccounts(tester, backend);

      await openEdit(tester);
      await enter(tester, nameField, 'Itaú');
      await save(tester);

      expect(find.text('Recarregar'), findsNothing);
    });

    testWidgets('409 de versão: Recarregar traz o atual e permite salvar', (
      tester,
    ) async {
      final backend = backendWithCard();
      backend.write = (_) async => conflict();
      await pumpAccounts(tester, backend);

      await openEdit(tester);
      await enter(tester, nameField, 'Meu nome');
      await save(tester);
      expect(find.text('Os dados mudaram; recarregue a tela.'), findsOneWidget);

      // Outra gravação tinha mudado o nome e o limite.
      backend
        ..accounts = [
          account(1, 'Itaú'),
          {
            ...creditCard(),
            'name': 'C6 Black',
            'creditLimit': '8000.00',
            'version': 4,
          },
        ]
        ..write = (_) async => json(account(2, 'C6'));
      await tap(tester, find.text('Recarregar'));

      expect(dialog, findsOneWidget);
      expect(find.text('Os dados mudaram; recarregue a tela.'), findsNothing);
      expect(find.text('Meu nome'), findsNothing);
      expect(find.text('8000,00'), findsOneWidget);

      await enter(tester, nameField, 'C6');
      await save(tester);

      expect(jsonDecode(backend.writes.last.body), {
        'name': 'C6',
        'version': 4,
      });
      expect(dialog, findsNothing);
    });

    testWidgets('Recarregar que falha mostra o erro e mantém o digitado', (
      tester,
    ) async {
      final backend = backendWithCard()..write = (_) async => conflict();
      await pumpAccounts(tester, backend);

      await openEdit(tester);
      await enter(tester, nameField, 'Meu nome');
      await save(tester);
      backend.list = (_) async =>
          problem(500, 'urn:pfm:erro-interno', 'Falhou.');
      await tap(tester, find.text('Recarregar'));

      expect(dialog, findsOneWidget);
      expect(
        find.descendant(of: dialog, matching: find.text('Falhou.')),
        findsOneWidget,
      );
      expect(find.text('Meu nome'), findsOneWidget);
    });
  });

  testWidgets('só o teclado: abre, preenche e salva', (tester) async {
    final semantics = tester.ensureSemantics();
    final backend = await pumpAccounts(tester, Backend());

    await tabTo(tester, find.text('+ Nova conta'));
    await press(tester, LogicalKeyboardKey.enter);
    // O diálogo abre no nome.
    tester.testTextInput.enterText('Itaú');
    await tester.pump();
    await tabTo(tester, find.text('Salvar'));
    await press(tester, LogicalKeyboardKey.enter);

    expect(backend.written, {'name': 'Itaú', 'type': 'CHECKING'});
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

      await pumpAccounts(tester, Backend(accounts: [creditCard()]));
      await expectAccessible();
      // O valor é lido por extenso.
      expect(
        find.bySemanticsLabel(RegExp('Limite 5.000 reais')),
        findsOneWidget,
      );

      await openEdit(tester);
      await expectAccessible();
      expect(
        tester.getSemantics(nameField),
        isSemantics(label: 'Nome', isTextField: true),
      );
      expect(find.byTooltip('Remover cartão 1'), findsOneWidget);
      semantics.dispose();
    });
  }
}
