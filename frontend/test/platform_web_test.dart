/// Só roda no navegador:
/// `flutter test --platform chrome test/platform_web_test.dart`.
@TestOn('browser')
library;

import 'package:finance_app/core/api/api_client.dart';
import 'package:finance_app/core/api/platform.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/browser_client.dart';
import 'package:web/web.dart' as web;

void main() {
  // Sem isto o cookie de sessão não vai ao backend, em outra origem.
  test('o cliente do app envia as credenciais e navega a página', () {
    final api = ApiClient.platform();

    expect(
      api.httpClient,
      isA<BrowserClient>().having(
        (client) => client.withCredentials,
        'withCredentials',
        isTrue,
      ),
    );
    expect(api.navigate, navigateTo);
  });

  // Só o fragmento muda: a página do teste continua a mesma.
  test('só a navegação sem replace entra no histórico', () {
    final page = web.window.location.href.split('#').first;
    final before = web.window.history.length;

    navigateTo('$page#assign', replace: false);
    expect(web.window.history.length, before + 1);

    navigateTo('$page#replace', replace: true);
    expect(web.window.location.hash, '#replace');
    expect(web.window.history.length, before + 1);
  });

  test('a rota sobrevive no sessionStorage até ser apagada', () {
    saveRoute('/cadastros');
    expect(readSavedRoute(), '/cadastros');
    expect(web.window.sessionStorage.getItem('pfm.rota'), '/cadastros');

    saveRoute(null);
    expect(readSavedRoute(), isNull);
  });

  // Sem isto a sessão expirada voltaria sempre ao Início.
  test('o cliente do app usa a rota e o sessionStorage do navegador', () {
    final api = ApiClient.platform();
    expect(api.currentRoute, currentPath);

    saveRoute('/cadastros');
    expect(api.takeSavedRoute(), '/cadastros');
    expect(readSavedRoute(), isNull);
  });
}
