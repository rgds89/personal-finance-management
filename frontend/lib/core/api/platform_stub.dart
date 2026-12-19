import 'package:http/http.dart' as http;

http.Client createHttpClient() => http.Client();

void navigateTo(String url, {required bool replace}) =>
    throw UnsupportedError('Navegação de página só existe no navegador: $url');

// Fora do navegador não há URL nem `sessionStorage`: nada é guardado.
String currentPath() => '/';

String? readSavedRoute() => null;

void saveRoute(String? path) {}
