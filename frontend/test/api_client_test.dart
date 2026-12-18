import 'dart:convert';

import 'package:finance_app/core/api/api_client.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

import 'support/app_harness.dart';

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
    expect(api.calls, [Uri.parse('http://localhost:8383/api/me')]);
    expect(api.navigations, isEmpty);
  });

  test('401 leva a página ao login', () async {
    final api = FakeApi(() async => http.Response('', 401));

    await expectLater(api.client.getMe(), throwsA(isA<Unauthenticated>()));

    expect(api.navigations, [loginUrl]);
    expect(api.replaced, [true]);
    expect(api.calls, hasLength(1));
  });

  test('o login do botão deixa a tela no histórico', () {
    final api = FakeApi();

    api.client.goToLogin();

    expect(api.navigations, [loginUrl]);
    expect(api.replaced, [false]);
    expect(api.calls, isEmpty);
  });

  test('outro status é falha, sem navegar', () async {
    final api = FakeApi(() async => http.Response('', 503));

    await expectLater(
      api.client.getMe(),
      throwsA(isA<ApiFailure>().having((e) => e.statusCode, 'status', 503)),
    );

    expect(api.navigations, isEmpty);
  });
}
