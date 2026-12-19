import 'package:http/browser_client.dart';
import 'package:http/http.dart' as http;
import 'package:web/web.dart' as web;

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
