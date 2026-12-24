import 'dart:async';
import 'dart:js_interop';

import 'package:http/browser_client.dart';
import 'package:http/http.dart' as http;
import 'package:web/web.dart' as web;

import 'platform_file.dart';

const _savedRouteKey = 'pfm.rota';

/// O cookie de sessão é do backend, em outra origem: sem credenciais ele não vai
/// junto (AD-1 e AD-10 de segurança).
http.Client createHttpClient() => BrowserClient()..withCredentials = true;

void navigateTo(String url, {required bool replace}) => replace
    ? web.window.location.replace(url)
    : web.window.location.assign(url);

String currentPath() => web.window.location.pathname;

String? readSavedRoute() => web.window.sessionStorage.getItem(_savedRouteKey);

/// Só o caminho da rota vai para o `sessionStorage`; `null` apaga.
void saveRoute(String? path) => path == null
    ? web.window.sessionStorage.removeItem(_savedRouteKey)
    : web.window.sessionStorage.setItem(_savedRouteKey, path);

/// Abre o seletor de arquivos do navegador; `null` quando o usuário desiste.
Future<PickedFile?> pickFile({required String accept}) {
  final input = web.HTMLInputElement()
    ..type = 'file'
    ..accept = accept;
  final picked = Completer<PickedFile?>();
  Future<void> read() async {
    final file = input.files?.item(0);
    if (file == null) return picked.complete(null);
    try {
      final buffer = await file.arrayBuffer().toDart;
      picked.complete((name: file.name, bytes: buffer.toDart.asUint8List()));
    } catch (error) {
      picked.completeError(error);
    }
  }

  input
    ..addEventListener('change', ((web.Event _) => unawaited(read())).toJS)
    ..addEventListener('cancel', ((web.Event _) => picked.complete(null)).toJS)
    ..click();
  return picked.future;
}
