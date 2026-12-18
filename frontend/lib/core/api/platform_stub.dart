import 'package:http/http.dart' as http;

http.Client createHttpClient() => http.Client();

void navigateTo(String url, {required bool replace}) =>
    throw UnsupportedError('Navegação de página só existe no navegador: $url');
