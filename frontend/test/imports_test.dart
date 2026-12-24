import 'dart:async';
import 'dart:convert';

import 'package:finance_app/core/data/imports_providers.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

Map<String, Object?> account(
  int id,
  String name, {
  List<String> formats = const ['ITAU_CHECKING_PDF'],
  bool active = true,
}) => {
  'id': id,
  'name': name,
  'type': 'CHECKING',
  'openingBalance': '0.00',
  'emergencyReserve': false,
  'importFormats': formats,
  'cards': <Object>[],
  'active': active,
  'version': 0,
};

http.Response json(Object body, [int status = 200]) => http.Response.bytes(
  utf8.encode(jsonEncode(body)),
  status,
  headers: {'content-type': 'application/json'},
);

http.Response refusal(int status, String reason, {int? batchId}) => json({
  'status': 'FAILED',
  'batchId': ?batchId,
  'errors': [
    {'level': 1, 'reason': reason},
  ],
  'warnings': <Object>[],
}, status);

class Backend {
  Backend({this.permissions = familiar});

  final Set<String> permissions;
  List<Map<String, Object?>> accounts = [
    account(1, 'Itaú corrente'),
    account(2, 'Cartão C6', formats: ['C6_CARD_PDF']),
    account(3, 'Conta antiga', active: false),
  ];
  Future<http.Response> Function(http.Request)? upload;

  /// O que o seletor devolve.
  PickedFile? file = (
    name: 'extrato.pdf',
    bytes: Uint8List.fromList(utf8.encode('%PDF-conteudo')),
  );
  String? accept;

  late final api = FakeApi.handling((request) async {
    if (request.url.path == '/api/me') {
      return meResponse(null, permissions: permissions);
    }
    if (request.method == 'GET') return json(accounts);
    return upload?.call(request) ??
        Future.value(refusal(422, 'O app ainda não lê.', batchId: 4));
  });

  Iterable<http.Request> get uploads =>
      api.requests.where((request) => request.method == 'POST');
}

final accountField = find.byKey(const Key('import-account'));
final passwordField = find.byKey(const Key('import-password'));
final chooseButton = find.widgetWithText(OutlinedButton, 'Escolher arquivo');
final sendButton = find.widgetWithText(FilledButton, 'Importar');
final againButton = find.text('Importar outro arquivo');
const recorded = 'A tentativa fica no Histórico de importações.';
const nothing =
    'Nada foi importado: o painel e o fôlego continuam como estavam.';

Future<Backend> pumpImport(WidgetTester tester, [Backend? backend]) async {
  final it = backend ?? Backend();
  await pumpApp(
    tester,
    location: '/importar',
    overrides: [
      apiOverride(it.api),
      filePickerProvider.overrideWithValue(({required accept}) async {
        it.accept = accept;
        return it.file;
      }),
    ],
  );
  return it;
}

Future<void> choose(WidgetTester tester, String name) async {
  await tester.tap(accountField);
  await tester.pumpAndSettle();
  await tester.tap(find.text(name).last);
  await tester.pumpAndSettle();
  await tester.tap(chooseButton);
  await tester.pumpAndSettle();
}

Future<void> send(WidgetTester tester) async {
  await tester.tap(sendButton);
  await tester.pumpAndSettle();
}

bool enabled(WidgetTester tester) =>
    tester.widget<FilledButton>(find.byType(FilledButton)).onPressed != null;

void main() {
  testWidgets('envia a conta e o arquivo e mostra a recusa registrada', (
    tester,
  ) async {
    final backend = await pumpImport(tester);
    expect(enabled(tester), isFalse);

    await choose(tester, 'Itaú corrente');
    expect(backend.accept, '.pdf,.ofx');
    expect(find.text('extrato.pdf'), findsOneWidget);
    expect(passwordField, findsNothing);
    await send(tester);

    final request = backend.uploads.single;
    expect(request.url.path, '/api/imports');
    expect(request.headers['X-XSRF-TOKEN'], 'token-1');
    expect(request.body, contains('name="accountId"'));
    expect(request.body, contains('filename="extrato.pdf"'));
    expect(request.body, contains('%PDF-conteudo'));
    expect(request.body, isNot(contains('name="password"')));
    expect(find.text('Importação recusada'), findsOneWidget);
    expect(find.textContaining('Itaú corrente · extrato.pdf'), findsOneWidget);
    expect(find.text('O app ainda não lê.'), findsOneWidget);
    expect(find.text(nothing), findsOneWidget);
    expect(find.text(recorded), findsOneWidget);

    await tester.tap(againButton);
    await tester.pumpAndSettle();
    // A conta fica; o arquivo, não.
    expect(find.text('Itaú corrente'), findsOneWidget);
    expect(find.text('extrato.pdf'), findsNothing);
    expect(enabled(tester), isFalse);
  });

  testWidgets('só contas ativas, e a senha só no C6, sem sobrar depois', (
    tester,
  ) async {
    final backend = await pumpImport(tester);
    await tester.tap(accountField);
    await tester.pumpAndSettle();
    expect(find.text('Conta antiga'), findsNothing);
    await tester.tap(find.text('Cartão C6').last);
    await tester.pumpAndSettle();
    await tester.enterText(passwordField, 'segredo');
    await tester.tap(chooseButton);
    await tester.pumpAndSettle();
    await send(tester);

    expect(backend.uploads.single.body, contains('name="password"'));
    expect(backend.uploads.single.body, contains('segredo'));
    await tester.tap(againButton);
    await tester.pumpAndSettle();
    expect(tester.widget<TextField>(passwordField).controller!.text, isEmpty);
  });

  testWidgets('trocar de conta limpa a senha', (tester) async {
    await pumpImport(tester);
    Future<void> pick(String name) async {
      await tester.tap(accountField);
      await tester.pumpAndSettle();
      await tester.tap(find.text(name).last);
      await tester.pumpAndSettle();
    }

    await pick('Cartão C6');
    await tester.enterText(passwordField, 'segredo');
    await pick('Itaú corrente');
    await pick('Cartão C6');

    expect(tester.widget<TextField>(passwordField).controller!.text, isEmpty);
  });

  for (final (status, reason, batchId) in [
    (413, 'O arquivo passa de 20 MB.', null),
    (422, 'Conta não encontrada.', null),
    (422, 'O arquivo não é um PDF nem um OFX.', null),
    (422, 'Este arquivo já foi importado.', null),
    (409, 'Já tem uma importação em andamento. Espere ela terminar.', null),
    (422, 'Senha incorreta.', 7),
    (422, 'Não foi possível ler o PDF: o arquivo está corrompido.', 8),
    (422, 'Erro interno ao ler o arquivo.', 9),
    (500, 'Erro interno ao ler o arquivo.', null),
  ]) {
    testWidgets('recusa $status: $reason', (tester) async {
      final backend = Backend()
        ..upload = (_) async => refusal(status, reason, batchId: batchId);
      await pumpImport(tester, backend);
      await choose(tester, 'Itaú corrente');
      await send(tester);

      expect(find.text('Importação recusada'), findsOneWidget);
      expect(find.text(reason), findsOneWidget);
      expect(find.text(nothing), findsOneWidget);
      expect(
        find.text(recorded),
        batchId == null ? findsNothing : findsOneWidget,
      );
    });
  }

  testWidgets('falha que não é da importação mantém o formulário', (
    tester,
  ) async {
    final backend = Backend()
      ..upload = (_) async => problem(
        503,
        'urn:pfm:iniciando',
        'O app está terminando de iniciar; tente de novo em instantes.',
      );
    await pumpImport(tester, backend);
    await choose(tester, 'Itaú corrente');
    await send(tester);

    expect(find.textContaining('terminando de iniciar'), findsOneWidget);
    expect(find.text('Importação recusada'), findsNothing);
    expect(find.text('extrato.pdf'), findsOneWidget);
    expect(enabled(tester), isTrue);
  });

  testWidgets('enquanto envia, o botão não envia de novo', (tester) async {
    final answer = Completer<http.Response>();
    final backend = Backend()..upload = (_) => answer.future;
    await pumpImport(tester, backend);
    await choose(tester, 'Itaú corrente');
    await tester.tap(sendButton);
    await tester.pump();

    expect(find.text('Enviando…'), findsOneWidget);
    expect(enabled(tester), isFalse);
    answer.complete(refusal(422, 'Recusado.'));
    await tester.pumpAndSettle();
    expect(backend.uploads, hasLength(1));
  });

  testWidgets('sem import:write não há item no menu nem tela', (tester) async {
    final permissions = {'account:read', 'import:read'};
    await pumpSignedIn(tester, permissions, location: '/importar');

    expect(find.byIcon(Icons.upload_file_outlined), findsNothing);
    expect(accountField, findsNothing);
    expect(find.text('Ir para o Início'), findsOneWidget);
  });

  testWidgets('só com o teclado: conta, arquivo, Importar e de novo', (
    tester,
  ) async {
    Future<void> press(LogicalKeyboardKey key) async {
      await tester.sendKeyEvent(key);
      await tester.pumpAndSettle();
    }

    Future<void> tabTo(Finder finder) async {
      for (var i = 0; i < 20; i++) {
        final focused = FocusManager.instance.primaryFocus!.context!;
        if (finder.evaluate().any(
          (target) => find
              .descendant(
                of: find.byWidget(target.widget),
                matching: find.byWidget(focused.widget),
              )
              .evaluate()
              .isNotEmpty,
        )) {
          return;
        }
        await press(LogicalKeyboardKey.tab);
      }
      fail('o Tab não chegou a $finder');
    }

    final backend = await pumpImport(tester);
    await tabTo(accountField);
    await press(LogicalKeyboardKey.enter);
    await press(LogicalKeyboardKey.arrowDown);
    await press(LogicalKeyboardKey.enter);
    await tabTo(chooseButton);
    await press(LogicalKeyboardKey.enter);
    await tabTo(sendButton);
    await press(LogicalKeyboardKey.enter);

    expect(backend.uploads, hasLength(1));
    await tabTo(find.widgetWithText(FilledButton, 'Importar outro arquivo'));
    await press(LogicalKeyboardKey.enter);
    expect(accountField, findsOneWidget);
  });

  for (final brightness in Brightness.values) {
    testWidgets('acessibilidade, tema ${brightness.name}', (tester) async {
      tester.platformDispatcher.platformBrightnessTestValue = brightness;
      addTearDown(tester.platformDispatcher.clearPlatformBrightnessTestValue);
      final semantics = tester.ensureSemantics();
      Future<void> check() async {
        await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
        await expectLater(tester, meetsGuideline(textContrastGuideline));
      }

      await pumpImport(tester);
      await check();
      await choose(tester, 'Cartão C6');
      await check();
      await send(tester);
      await check();
      semantics.dispose();
    });
  }
}
