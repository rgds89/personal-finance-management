import 'dart:convert';
import 'dart:typed_data';

import 'package:finance_app/core/api/api_client.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

import 'support/app_harness.dart';

const invalidCsrf = 'urn:pfm:auth:csrf-invalido';
const csrfDetail = 'Não foi possível confirmar o pedido. Tente de novo.';

/// Responde o `/api/me` com um token novo a cada chamada e o resto por [write].
FakeApi apiWith(http.Response Function(http.Request request) write) {
  var tokens = 0;
  return FakeApi.handling((request) async {
    if (request.url.path == '/api/me') {
      return meResponse(null, csrfToken: 'token-${++tokens}');
    }
    return write(request);
  });
}

final writes = <String, Future<Object?> Function(ApiClient)>{
  'POST': (client) => client.post('/api/x', body: {'nome': 'João'}),
  'PUT': (client) => client.put('/api/x', body: {'nome': 'João'}),
  'PATCH': (client) => client.patch('/api/x', body: {'nome': 'João'}),
  'DELETE': (client) => client.delete('/api/x'),
};

Future<Object?> upload(ApiClient client) => client.upload(
  '/api/imports',
  fields: {'accountId': '7'},
  files: [
    (
      field: 'file',
      filename: 'extrato.csv',
      bytes: Uint8List.fromList(utf8.encode('linha-do-extrato')),
    ),
  ],
);

Matcher failure(int status, {String? detail}) => throwsA(
  isA<ApiFailure>()
      .having((e) => e.statusCode, 'status', status)
      .having((e) => e.detail, 'detail', detail),
);

void main() {
  test('200 vira Me, com o corpo lido como UTF-8', () async {
    final api = FakeApi(
      () async => http.Response.bytes(
        utf8.encode(
          jsonEncode({
            'appUserId': 1,
            'username': 'joao',
            'memberId': null,
            'memberName': 'João',
            'permissions': ['account:write', 'insights:read'],
            'csrfToken': 't',
          }),
        ),
        200,
        // Sem charset, como o Spring responde.
        headers: {'content-type': 'application/json'},
      ),
    );

    final me = await api.client.getMe();

    expect(me.displayName, 'João');
    expect(me.permissions, {'account:write', 'insights:read'});
    expect(me.csrfToken, 't');
    expect(api.calls, [Uri.parse('http://localhost:8383/api/me')]);
    expect(api.navigations, isEmpty);
  });

  for (final MapEntry(key: method, value: write) in writes.entries) {
    test('$method leva o X-XSRF-TOKEN do /api/me; 204 vira nulo', () async {
      final api = apiWith((_) => http.Response('', 204));

      await api.client.getMe();
      expect(await write(api.client), isNull);

      expect(api.log, ['GET /api/me', '$method /api/x']);
      expect(api.requests.first.headers, isNot(contains('X-XSRF-TOKEN')));
      final request = api.requests.last;
      expect(request.headers['X-XSRF-TOKEN'], 'token-1');
      if (method != 'DELETE') {
        expect(request.headers['Content-Type'], startsWith('application/json'));
        expect(jsonDecode(request.body), {'nome': 'João'});
      }
    });
  }

  test('o upload é multipart, com o token, os campos e os bytes', () async {
    final api = apiWith((_) => http.Response('', 204));

    await api.client.getMe();
    await upload(api.client);

    final request = api.requests.last;
    expect(request.method, 'POST');
    expect(request.headers['X-XSRF-TOKEN'], 'token-1');
    expect(
      request.headers['content-type'],
      startsWith('multipart/form-data; boundary='),
    );
    expect(request.body, contains('name="accountId"'));
    expect(request.body, contains('filename="extrato.csv"'));
    expect(request.body, contains('linha-do-extrato'));
  });

  test('GET não leva o token, e o corpo JSON volta decodificado', () async {
    final api = apiWith(
      (_) => http.Response(
        '{"total": 2}',
        200,
        headers: {'content-type': 'application/json'},
      ),
    );

    await api.client.getMe();

    expect(await api.client.get('/api/x'), {'total': 2});
    expect(api.requests.last.headers, isNot(contains('X-XSRF-TOKEN')));
  });

  final calls = <String, Future<Object?> Function(ApiClient)>{
    'getMe': (client) => client.getMe(),
    'GET': (client) => client.get('/api/x'),
    ...writes,
    'upload': upload,
  };
  for (final MapEntry(key: name, value: call) in calls.entries) {
    test('401 em $name: guarda a rota e vai ao login, sem repetir', () async {
      final api = FakeApi(
        () async => problem(
          401,
          'urn:pfm:auth:nao-autenticado',
          'Entre para continuar.',
        ),
      )..path = '/cadastros';

      await expectLater(call(api.client), throwsA(isA<Unauthenticated>()));

      expect(api.savedRoute, '/cadastros');
      expect(api.navigations, [loginUrl]);
      expect(api.replaced, [true]);
      expect(api.requests, hasLength(1));
    });
  }

  test('a rota guardada é entregue uma única vez', () {
    final api = FakeApi()..savedRoute = '/cadastros';

    expect(api.client.takeSavedRoute(), '/cadastros');
    expect(api.savedRoute, isNull);
    expect(api.client.takeSavedRoute(), isNull);
  });

  test('o login do botão deixa a tela no histórico', () {
    final api = FakeApi();

    api.client.goToLogin();

    expect(api.navigations, [loginUrl]);
    expect(api.replaced, [false]);
    expect(api.calls, isEmpty);
  });

  for (final MapEntry(key: name, value: call) in {
    ...writes,
    'upload': upload,
  }.entries) {
    test(
      'csrf-invalido em $name: novo /api/me e uma única repetição',
      () async {
        var refused = false;
        final api = apiWith((_) {
          if (refused) return http.Response('', 204);
          refused = true;
          return problem(403, invalidCsrf, csrfDetail);
        });

        await api.client.getMe();
        await call(api.client);

        final [_, first, _, second] = api.requests;
        expect(api.log[2], 'GET /api/me');
        expect(first.headers['X-XSRF-TOKEN'], 'token-1');
        expect(second.headers['X-XSRF-TOKEN'], 'token-2');
        expect(second.url, first.url);
        // O multipart é remontado com outro separador, com o mesmo conteúdo.
        String content(http.Request request) => request.body.replaceAll(
          RegExp(r'--dart-http-boundary-[^\r\n]+'),
          '',
        );
        expect(content(second), content(first));
      },
    );
  }

  // Outra aba saiu e entrou com outro usuário: o token desta já não vale, e o
  // novo é de outra pessoa.
  for (final MapEntry(key: name, value: call) in {
    ...writes,
    'upload': upload,
    'getMe': (ApiClient client) => client.getMe(),
  }.entries) {
    test(
      'outro usuário em $name: nada é repetido, e o app recarrega',
      () async {
        var username = 'maria';
        final api = FakeApi.handling(
          (request) async => request.url.path == '/api/me'
              ? meResponse(null, username: username)
              : problem(403, invalidCsrf, csrfDetail),
        )..savedRoute = '/cadastros';
        await api.client.getMe();
        username = 'joao';

        await expectLater(call(api.client), throwsA(isA<Unauthenticated>()));

        expect(api.navigations, ['/']);
        expect(api.replaced, [true]);
        expect(api.savedRoute, isNull);
        expect(
          api.log.where((entry) => entry.endsWith('/api/x')),
          hasLength(name == 'getMe' || name == 'upload' ? 0 : 1),
        );
        expect(api.log.last, 'GET /api/me');
      },
    );
  }

  test('outro usuário no Sair: o outro continua logado', () async {
    var username = 'maria';
    final api = FakeApi.handling(
      (request) async => request.url.path == '/api/me'
          ? meResponse(null, username: username)
          : problem(403, invalidCsrf, csrfDetail),
    );
    await api.client.getMe();
    username = 'joao';

    await api.client.logout();

    expect(api.log, ['GET /api/me', 'POST /api/logout', 'GET /api/me']);
    expect(api.navigations, ['/']);
    expect(api.savedRoute, isNull);
  });

  test('csrf-invalido de novo: falha com o detail, sem terceira vez', () async {
    final api = apiWith((_) => problem(403, invalidCsrf, csrfDetail));

    await api.client.getMe();

    await expectLater(
      api.client.post('/api/x'),
      failure(403, detail: csrfDetail),
    );
    expect(api.log, [
      'GET /api/me',
      'POST /api/x',
      'GET /api/me',
      'POST /api/x',
    ]);
  });

  for (final (status, type, detail) in [
    (403, 'urn:pfm:auth:sem-permissao', 'Você não tem acesso a esta área.'),
    (503, 'urn:pfm:iniciando', 'O app está terminando de iniciar.'),
  ]) {
    test('$type: falha com o detail, sem repetir', () async {
      final api = apiWith((_) => problem(status, type, detail));

      await api.client.getMe();

      await expectLater(
        api.client.post('/api/x'),
        failure(status, detail: detail),
      );
      expect(api.requests, hasLength(2));
    });
  }

  test('erro de validação traz os campos', () async {
    final api = apiWith(
      (_) => problem(
        400,
        'urn:pfm:household:invalido',
        'Confira os campos.',
        errors: [
          {'field': 'nome', 'message': 'Informe o nome.'},
        ],
      ),
    );

    await expectLater(
      api.client.post('/api/x'),
      throwsA(
        isA<ApiFailure>().having((e) => e.errors, 'errors', [
          (field: 'nome', message: 'Informe o nome.'),
        ]),
      ),
    );
  });

  for (final (name, response) in [
    (
      'application/json',
      http.Response(
        '{"detail": "interno"}',
        500,
        headers: {'content-type': 'application/json'},
      ),
    ),
    ('sem Content-Type', http.Response('<html>', 502)),
    (
      'problem+json que não é JSON',
      http.Response(
        '<html>',
        500,
        headers: {'content-type': 'application/problem+json'},
      ),
    ),
  ]) {
    test('erro $name: falha sem detail', () async {
      final api = apiWith((_) => response);

      await expectLater(
        api.client.post('/api/x'),
        failure(response.statusCode),
      );
      expect(api.requests, hasLength(1));
    });
  }

  test('só a resposta de quem tem sessão renova o tempo dela', () async {
    var status = 204;
    final api = apiWith((_) => http.Response('', status));
    int renewals() => api.client.sessionRenewals.value;

    await api.client.getMe();
    await api.client.post('/api/x');
    expect(renewals(), 2);

    status = 500;
    await expectLater(api.client.post('/api/x'), failure(500));
    expect(renewals(), 3);

    status = 401;
    await expectLater(
      api.client.post('/api/x'),
      throwsA(isA<Unauthenticated>()),
    );
    expect(renewals(), 3);
  });
}
