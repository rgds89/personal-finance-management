import 'dart:convert';

import 'package:finance_app/core/api/api_client.dart';
import 'package:finance_app/core/api/me.dart';
import 'package:finance_app/core/app_provider_scope.dart';
import 'package:finance_app/core/data/accounts_providers.dart';
import 'package:finance_app/core/data/me_providers.dart';
import 'package:finance_app/core/data/members_providers.dart';
import 'package:finance_app/core/routing/app_shell.dart';
import 'package:finance_app/main.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// As permissões de cada perfil no catálogo do AD-8.
const titular = {
  'account:read',
  'account:write',
  'member:read',
  'member:write',
  'category:read',
  'category:write',
  'counterparty:read',
  'counterparty:write',
  'debt:read',
  'debt:write',
  'settings:read',
  'settings:write',
  'import:read',
  'import:write',
  'planning:read',
  'planning:write',
  'payroll:read',
  'payroll:write',
  'transaction:read',
  'classification:write',
  'cash:write',
  'adjustment:write',
  'insights:read',
};

const familiar = {
  'account:read',
  'member:read',
  'category:read',
  'counterparty:read',
  'debt:read',
  'settings:read',
  'import:read',
  'import:write',
  'planning:read',
  'planning:write',
  'payroll:read',
  'payroll:write',
  'transaction:read',
  'classification:write',
  'cash:write',
  'insights:read',
};

const loginUrl = 'http://localhost:8383/oauth2/authorization/keycloak';

/// Um `ApiClient` de verdade sobre um HTTP de mentira, que anota as requisições,
/// as navegações de página e a rota guardada.
final class FakeApi {
  FakeApi([Future<http.Response> Function()? respond])
    : _handle = ((_) =>
          respond?.call() ?? Future.value(http.Response('', 500)));

  /// Responde olhando a requisição.
  FakeApi.handling(this._handle);

  final Future<http.Response> Function(http.Request) _handle;
  final List<http.Request> requests = [];
  final List<String> navigations = [];

  /// De cada navegação, se a página saiu do histórico.
  final List<bool> replaced = [];

  /// A rota atual do navegador e a guardada no `sessionStorage`.
  String path = '/';
  String? savedRoute;

  List<Uri> get calls => [for (final request in requests) request.url];

  /// `MÉTODO /caminho` de cada requisição, na ordem.
  List<String> get log => [
    for (final request in requests) '${request.method} ${request.url.path}',
  ];

  late final ApiClient client = ApiClient(
    httpClient: MockClient((request) {
      requests.add(request);
      return _handle(request);
    }),
    navigate: (url, {required replace}) {
      navigations.add(url);
      replaced.add(replace);
    },
    currentPath: () => path,
    readSavedRoute: () => savedRoute,
    saveRoute: (route) => savedRoute = route,
  );
}

http.Response meResponse(
  String? memberName, {
  Iterable<String> permissions = const ['insights:read'],
  String csrfToken = 'token-1',
  String username = 'maria',
}) => http.Response(
  jsonEncode({
    'username': username,
    'memberName': memberName,
    'permissions': [...permissions],
    'csrfToken': csrfToken,
  }),
  200,
  headers: {'content-type': 'application/json'},
);

/// Um `ProblemDetail` como o backend responde.
http.Response problem(
  int status,
  String type,
  String detail, {
  List<Map<String, String>>? errors,
}) => http.Response.bytes(
  utf8.encode(
    jsonEncode({
      'type': type,
      'status': status,
      'detail': detail,
      'errors': ?errors,
    }),
  ),
  status,
  headers: {'content-type': 'application/problem+json;charset=UTF-8'},
);

Override apiOverride(FakeApi api) =>
    apiClientProvider.overrideWithValue(api.client);

/// Monta o app com [overrides] no escopo do app, sem retry.
Future<void> pumpApp(
  WidgetTester tester, {
  String location = '/',
  required List<Override> overrides,
}) async {
  await tester.pumpWidget(
    AppProviderScope(
      overrides: overrides,
      child: FinanceApp(initialLocation: location),
    ),
  );
  await tester.pumpAndSettle();
}

/// O app de quem tem [permissions], sem nenhuma conta nem membro cadastrado.
Future<void> pumpSignedIn(
  WidgetTester tester,
  Set<String> permissions, {
  String location = '/',
}) => pumpApp(
  tester,
  location: location,
  overrides: [
    meProvider.overrideWith(
      (ref) async => Me(
        username: 'maria',
        memberName: 'Maria Silva',
        permissions: permissions,
      ),
    ),
    accountsProvider.overrideWith((ref) async => const <Account>[]),
    membersProvider.overrideWith((ref) async => const <Member>[]),
  ],
);

/// Onde o app está.
String currentLocation(WidgetTester tester) =>
    GoRouter.of(tester.element(find.byType(AppShell))).state.uri.toString();
