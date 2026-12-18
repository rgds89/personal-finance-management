import 'package:finance_app/core/api/api_client.dart';
import 'package:finance_app/core/api/me.dart';
import 'package:finance_app/core/app_provider_scope.dart';
import 'package:finance_app/core/data/me_providers.dart';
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

/// Um `ApiClient` de verdade sobre um HTTP de mentira, que anota as chamadas e
/// as navegações de página.
final class FakeApi {
  FakeApi([Future<http.Response> Function()? respond])
    : _respond = respond ?? (() async => http.Response('', 500));

  final Future<http.Response> Function() _respond;
  final List<Uri> calls = [];
  final List<String> navigations = [];

  /// De cada navegação, se a página saiu do histórico.
  final List<bool> replaced = [];

  late final ApiClient client = ApiClient(
    httpClient: MockClient((request) {
      calls.add(request.url);
      return _respond();
    }),
    navigate: (url, {required replace}) {
      navigations.add(url);
      replaced.add(replace);
    },
  );
}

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

/// O app de quem tem [permissions].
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
  ],
);

/// Onde o app está.
String currentLocation(WidgetTester tester) =>
    GoRouter.of(tester.element(find.byType(AppShell))).state.uri.toString();
