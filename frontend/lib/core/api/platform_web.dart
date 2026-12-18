import 'package:http/browser_client.dart';
import 'package:http/http.dart' as http;
import 'package:web/web.dart' as web;

/// O cookie de sessão é do backend, em outra origem: sem credenciais ele não vai
/// junto (AD-1 e AD-10 de segurança).
http.Client createHttpClient() => BrowserClient()..withCredentials = true;

void navigateTo(String url, {required bool replace}) => replace
    ? web.window.location.replace(url)
    : web.window.location.assign(url);
