/// Só roda no navegador:
/// `flutter test --platform chrome test/platform_web_test.dart`.
@TestOn('browser')
library;

import 'dart:js_interop';
import 'dart:js_interop_unsafe';
import 'dart:typed_data';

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

  // Sem diálogo no teste: o `click` do seletor é trocado por uma escolha.
  Future<PickedFile?> pickWith(void Function(web.HTMLInputElement) act) async {
    final prototype =
        (globalContext['HTMLInputElement']! as JSObject)['prototype']!
            as JSObject;
    prototype['click'] = ((web.HTMLInputElement input) => act(
      input,
    )).toJSCaptureThis;
    addTearDown(() => prototype.delete('click'.toJS));
    return pickFile(accept: '.pdf,.ofx');
  }

  test('o seletor devolve o nome e os bytes escolhidos', () async {
    final picked = await pickWith((input) {
      expect(input.type, 'file');
      expect(input.accept, '.pdf,.ofx');
      final chosen = web.DataTransfer()
        ..items.add(
          web.File(
            [
              Uint8List.fromList([37, 80, 68, 70]).toJS,
            ].toJS,
            'extrato.pdf',
          ),
        );
      input.files = chosen.files;
      input.dispatchEvent(web.Event('change'));
    });

    expect(picked!.name, 'extrato.pdf');
    expect(picked.bytes, [37, 80, 68, 70]);
  });

  test('o seletor cancelado não devolve nada', () async {
    final picked = await pickWith(
      (input) => input.dispatchEvent(web.Event('cancel')),
    );

    expect(picked, isNull);
  });
}
