import 'dart:async';

import 'package:finance_app/core/api/api_failure.dart';
import 'package:finance_app/core/session/login_error.dart';
import 'package:finance_app/shared/api_error.dart';
import 'package:flutter/semantics.dart' show SemanticsRole;
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

const warningTitle = 'Sua sessão expira em 2 minutos';
const warningMessage = 'o que não foi salvo será perdido';
const ownText = 'Não foi possível concluir. Tente de novo.';

final userMenu = find.byIcon(Icons.person_outline);
final warning = find.byType(AlertDialog);

/// O app sobre um `ApiClient` simulado: o `/api/me` por [me] e o resto por
/// [logout].
Future<FakeApi> pumpSession(
  WidgetTester tester, {
  String location = '/',
  Set<String> permissions = titular,
  String? savedRoute,
  Future<http.Response> Function()? me,
  Future<http.Response> Function()? logout,
}) async {
  final api =
      FakeApi.handling((request) {
          if (request.url.path == '/api/me') {
            return me?.call() ??
                Future.value(meResponse(null, permissions: permissions));
          }
          if (const {
            '/api/accounts',
            '/api/members',
          }.contains(request.url.path)) {
            return Future.value(
              http.Response(
                '[]',
                200,
                headers: {'content-type': 'application/json'},
              ),
            );
          }
          return logout?.call() ?? Future.value(http.Response('', 204));
        })
        ..path = location
        ..savedRoute = savedRoute;
  await pumpApp(tester, location: location, overrides: [apiOverride(api)]);
  return api;
}

Future<void> wait(WidgetTester tester, Duration duration) async {
  await tester.pump(duration);
  await tester.pumpAndSettle();
}

Future<void> tap(WidgetTester tester, Finder finder) async {
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

Future<void> signOut(WidgetTester tester) async {
  await tap(tester, userMenu);
  await tap(tester, find.text('Sair'));
}

void main() {
  group('volta do login', () {
    testWidgets('vai à rota guardada uma única vez e apaga a chave', (
      tester,
    ) async {
      final api = await pumpSession(tester, savedRoute: '/cadastros');

      expect(currentLocation(tester), '/cadastros');
      expect(api.savedRoute, isNull);

      await tap(tester, find.byIcon(Icons.home_outlined));
      expect(currentLocation(tester), '/');
    });

    testWidgets('depois de um 401, a mesma rota', (tester) async {
      var signedIn = false;
      final api = await pumpSession(
        tester,
        location: '/cadastros',
        me: () async => signedIn
            ? meResponse(null, permissions: titular)
            : http.Response('', 401),
      );
      expect(api.savedRoute, '/cadastros');
      expect(api.navigations, [loginUrl]);

      // O backend volta sempre para a raiz do front.
      signedIn = true;
      await tester.pumpWidget(const SizedBox());
      await pumpApp(tester, overrides: [apiOverride(api)]);

      expect(currentLocation(tester), '/cadastros');
      expect(api.savedRoute, isNull);
    });

    testWidgets('rota desconhecida é ignorada', (tester) async {
      final api = await pumpSession(tester, savedRoute: '//exemplo');

      expect(currentLocation(tester), '/');
      expect(api.savedRoute, isNull);
    });
  });

  group('login-erro', () {
    const failed = 'Não foi possível entrar. Tente de novo.';
    for (final (reason, message) in [
      (
        'usuario-nao-cadastrado',
        'Seu usuário ainda não tem acesso ao app. Peça ao titular para liberar.',
      ),
      ('usuario-inativo', 'Seu acesso está desativado. Fale com o titular.'),
      ('falha-login', failed),
      ('outro', failed),
      ('', failed),
    ]) {
      testWidgets('"$reason": microcopy, Entrar e nenhuma chamada', (
        tester,
      ) async {
        final api = await pumpSession(tester, location: '/?login-erro=$reason');
        await wait(tester, const Duration(minutes: 60));

        expect(find.text(message), findsOneWidget);
        expect(api.requests, isEmpty);
        expect(api.navigations, isEmpty);

        await tap(tester, find.text('Entrar'));
        expect(api.navigations, [loginUrl]);
        expect(api.requests, isEmpty);
      });
    }

    test('com OWNER_DISPLAY_NAME, o nome do titular', () {
      expect(
        loginErrorMessage('usuario-nao-cadastrado', owner: 'Ana'),
        'Seu usuário ainda não tem acesso ao app. Peça ao Ana para liberar.',
      );
      expect(
        loginErrorMessage('usuario-inativo', owner: ' Ana '),
        'Seu acesso está desativado. Fale com o Ana.',
      );
    });
  });

  group('aviso de sessão', () {
    testWidgets('aos 28 minutos, e não antes', (tester) async {
      final api = await pumpSession(tester);

      await wait(tester, const Duration(minutes: 27, seconds: 59));
      expect(warning, findsNothing);

      await wait(tester, const Duration(seconds: 1));
      expect(find.text(warningTitle), findsOneWidget);
      expect(find.text(warningMessage), findsOneWidget);
      expect(find.text('Continuar'), findsOneWidget);
      expect(api.log, ['GET /api/me', 'GET /api/accounts']);
    });

    testWidgets('não fecha por Esc nem por clique fora', (tester) async {
      await pumpSession(tester);
      await wait(tester, const Duration(minutes: 28));

      await tester.sendKeyEvent(LogicalKeyboardKey.escape);
      await tester.pumpAndSettle();
      await tester.tapAt(const Offset(5, 5));
      await tester.pumpAndSettle();

      expect(warning, findsOneWidget);
    });

    testWidgets('parado por 60 minutos: nenhuma chamada além das da entrada', (
      tester,
    ) async {
      final api = await pumpSession(tester);

      for (var minute = 0; minute < 60; minute++) {
        await wait(tester, const Duration(minutes: 1));
      }

      expect(warning, findsOneWidget);
      expect(api.log, ['GET /api/me', 'GET /api/accounts']);
      expect(api.navigations, isEmpty);
    });

    testWidgets('outra requisição recomeça os 28 minutos', (tester) async {
      final api = await pumpSession(tester);
      await wait(tester, const Duration(minutes: 20));

      await api.client.get('/api/x');
      await wait(tester, const Duration(minutes: 27));
      expect(warning, findsNothing);

      await wait(tester, const Duration(minutes: 1));
      expect(warning, findsOneWidget);
    });

    testWidgets('navegar pelo menu não recomeça o tempo', (tester) async {
      // Sem `member:read`, Cadastros não pede nada à API.
      await pumpSession(tester, permissions: {'account:write'});
      await wait(tester, const Duration(minutes: 20));

      await tap(tester, find.byIcon(Icons.folder_outlined));
      await wait(tester, const Duration(minutes: 8));

      expect(warning, findsOneWidget);
    });

    testWidgets('Continuar: um /api/me, fecha e rearma', (tester) async {
      final api = await pumpSession(tester);
      await wait(tester, const Duration(minutes: 28));

      await tap(tester, find.text('Continuar'));

      expect(warning, findsNothing);
      expect(api.log, ['GET /api/me', 'GET /api/accounts', 'GET /api/me']);

      await wait(tester, const Duration(minutes: 27));
      expect(warning, findsNothing);
      await wait(tester, const Duration(minutes: 1));
      expect(warning, findsOneWidget);
    });

    testWidgets('Continuar sem rede: mensagem no diálogo, que continua', (
      tester,
    ) async {
      final semantics = tester.ensureSemantics();
      var online = true;
      final api = await pumpSession(
        tester,
        me: () async =>
            online ? meResponse(null) : throw http.ClientException('sem rede'),
      );
      await wait(tester, const Duration(minutes: 28));
      online = false;

      await tap(tester, find.text('Continuar'));

      expect(warning, findsOneWidget);
      expect(find.text(ownText), findsOneWidget);
      expect(
        tester.getSemantics(find.text(ownText)),
        isSemantics(isLiveRegion: true),
      );
      expect(api.requests, hasLength(2));

      online = true;
      await tap(tester, find.text('Continuar'));
      expect(warning, findsNothing);
      semantics.dispose();
    });

    testWidgets(
      'Continuar com a sessão vencida: guarda a rota e vai ao login',
      (tester) async {
        var alive = true;
        final api = await pumpSession(
          tester,
          location: '/cadastros',
          me: () async => alive
              ? meResponse(null, permissions: titular)
              : http.Response('', 401),
        );
        await wait(tester, const Duration(minutes: 45));
        alive = false;

        await tap(tester, find.text('Continuar'));

        expect(api.savedRoute, '/cadastros');
        expect(api.navigations, [loginUrl]);
        expect(api.log, ['GET /api/me', 'GET /api/accounts', 'GET /api/me']);
      },
    );

    testWidgets('Continuar com outro usuário: recarrega o app', (tester) async {
      var username = 'maria';
      final api = await pumpSession(
        tester,
        me: () async => meResponse(null, username: username),
      );
      await wait(tester, const Duration(minutes: 28));
      username = 'joao';

      await tap(tester, find.text('Continuar'));

      expect(api.navigations, ['/']);
      expect(api.replaced, [true]);
    });

    testWidgets('clicar duas vezes em Continuar faz uma só chamada', (
      tester,
    ) async {
      Completer<http.Response>? pending;
      final api = await pumpSession(
        tester,
        me: () => pending?.future ?? Future.value(meResponse(null)),
      );
      await wait(tester, const Duration(minutes: 28));
      pending = Completer();

      await tester.tap(find.text('Continuar'));
      await tester.pump();
      await tester.tap(find.text('Continuar'));
      pending.complete(meResponse(null));
      await tester.pumpAndSettle();

      expect(api.requests, hasLength(2));
      expect(warning, findsNothing);
    });

    testWidgets('anunciado como diálogo de alerta', (tester) async {
      final semantics = tester.ensureSemantics();
      await pumpSession(tester);
      await wait(tester, const Duration(minutes: 28));

      expect(
        find.semantics.byPredicate(
          (node) => node.role == SemanticsRole.alertDialog,
        ),
        findsOne,
      );
      semantics.dispose();
    });
  });

  group('Sair', () {
    testWidgets('POST /api/logout com o token; no 204, recarrega em /', (
      tester,
    ) async {
      final api = await pumpSession(tester, location: '/cadastros');

      await signOut(tester);

      expect(api.log, ['GET /api/me', 'GET /api/accounts', 'POST /api/logout']);
      expect(api.requests.last.headers['X-XSRF-TOKEN'], 'token-1');
      expect(api.navigations, ['/']);
      expect(api.replaced, [true]);
      expect(api.savedRoute, isNull);
    });

    testWidgets('401: já saiu, sem guardar rota e sem ir ao login', (
      tester,
    ) async {
      final api = await pumpSession(
        tester,
        location: '/cadastros',
        logout: () async => http.Response('', 401),
      );

      await signOut(tester);

      expect(api.navigations, ['/']);
      expect(api.savedRoute, isNull);
      expect(find.byType(SnackBar), findsNothing);
    });

    for (final (name, respond, message) in [
      (
        '503 iniciando',
        () async => problem(
          503,
          'urn:pfm:iniciando',
          'O app está terminando de iniciar.',
        ),
        'O app está terminando de iniciar.',
      ),
      (
        '403 sem-permissao',
        () async => problem(
          403,
          'urn:pfm:auth:sem-permissao',
          'Você não tem acesso a esta área.',
        ),
        'Você não tem acesso a esta área.',
      ),
      ('500 sem ProblemDetail', () async => http.Response('', 500), ownText),
      ('sem rede', () async => throw http.ClientException('sem rede'), ownText),
    ]) {
      testWidgets(
        '$name: snackbar, uma única chamada, e dá para tentar de novo',
        (tester) async {
          final api = await pumpSession(tester, logout: respond);

          await signOut(tester);
          expect(find.text(message), findsOneWidget);

          await wait(tester, const Duration(minutes: 1));
          expect(api.navigations, isEmpty);
          expect(api.log, [
            'GET /api/me',
            'GET /api/accounts',
            'POST /api/logout',
          ]);

          await signOut(tester);
          expect(api.requests, hasLength(4));
        },
      );
    }

    // Token vencido e sessão também: o /api/me da repetição responde 401.
    testWidgets('csrf-invalido e sem sessão no /api/me: já saiu', (
      tester,
    ) async {
      var alive = true;
      final api = await pumpSession(
        tester,
        location: '/cadastros',
        me: () async => alive
            ? meResponse(null, permissions: titular)
            : http.Response('', 401),
        logout: () async {
          alive = false;
          return problem(403, 'urn:pfm:auth:csrf-invalido', 'Tente de novo.');
        },
      );

      await signOut(tester);

      expect(api.log, [
        'GET /api/me',
        'GET /api/accounts',
        'POST /api/logout',
        'GET /api/me',
      ]);
      expect(api.navigations, ['/']);
      expect(api.savedRoute, isNull);
    });

    testWidgets('clicar de novo enquanto sai não repete o POST', (
      tester,
    ) async {
      final pending = Completer<http.Response>();
      final api = await pumpSession(tester, logout: () => pending.future);

      await signOut(tester);
      await signOut(tester);
      pending.complete(http.Response('', 204));
      await tester.pumpAndSettle();

      expect(api.log, ['GET /api/me', 'GET /api/accounts', 'POST /api/logout']);
    });
  });

  test('o erro mostra o detail; sem ele, o texto do front', () {
    expect(
      apiErrorMessage(const ApiFailure(503, detail: 'Do backend.')),
      'Do backend.',
    );
    expect(apiErrorMessage(const ApiFailure(500)), ownText);
    expect(apiErrorMessage(Exception('x')), ownText);
  });

  for (final brightness in Brightness.values) {
    testWidgets(
      'menu do usuário e aviso acessíveis no tema ${brightness.name}',
      (tester) async {
        tester.platformDispatcher.platformBrightnessTestValue = brightness;
        addTearDown(tester.platformDispatcher.clearPlatformBrightnessTestValue);
        final semantics = tester.ensureSemantics();
        await pumpSession(tester);
        Future<void> expectAccessible() async {
          await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
          await expectLater(tester, meetsGuideline(textContrastGuideline));
        }

        await tap(tester, userMenu);
        expect(find.text('Sair'), findsOneWidget);
        await expectAccessible();

        await tester.sendKeyEvent(LogicalKeyboardKey.escape);
        await tester.pumpAndSettle();
        await wait(tester, const Duration(minutes: 28));
        await expectAccessible();
        semantics.dispose();
      },
    );
  }
}
