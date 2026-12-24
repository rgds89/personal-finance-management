/// O único caminho até `/api` (AD-12).
library;

import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import 'api_failure.dart';
import 'me.dart';
import 'platform.dart';

export 'api_failure.dart';

/// A URL do backend, igual a `app.backend-url`.
const apiBaseUrl = String.fromEnvironment(
  'API_BASE_URL',
  defaultValue: 'http://localhost:8383',
);

/// Sai do app para [url]; com [replace], a página atual sai do histórico.
typedef Navigate = void Function(String url, {required bool replace});

/// Um arquivo de um envio multipart. Os bytes ficam em memória só até a
/// resposta.
typedef UploadFile = ({String field, String filename, Uint8List bytes});

const _csrfHeader = 'X-XSRF-TOKEN';
const _invalidCsrf = 'urn:pfm:auth:csrf-invalido';

class ApiClient {
  ApiClient({
    required this._httpClient,
    required this._navigate,
    required this._currentPath,
    required this._readSavedRoute,
    required this._saveRoute,
    this.baseUrl = apiBaseUrl,
  });

  /// O cliente do app no navegador.
  factory ApiClient.platform() => ApiClient(
    httpClient: createHttpClient(),
    navigate: navigateTo,
    currentPath: currentPath,
    readSavedRoute: readSavedRoute,
    saveRoute: saveRoute,
  );

  final http.Client _httpClient;
  final Navigate _navigate;
  final String Function() _currentPath;
  final String? Function() _readSavedRoute;
  final void Function(String? path) _saveRoute;
  final String baseUrl;

  String? _csrfToken;

  /// De quem é esta página: o do primeiro `/api/me`.
  String? _username;
  final _sessionRenewals = ValueNotifier<int>(0);

  /// Muda a cada resposta de uma requisição com sessão: é quando os 30 minutos
  /// dela recomeçam (AD-13). O cliente só avisa; quem conta o tempo é a tela.
  ValueListenable<int> get sessionRenewals => _sessionRenewals;

  /// Para o teste no Chrome conferir o que [ApiClient.platform] montou.
  @visibleForTesting
  http.Client get httpClient => _httpClient;

  @visibleForTesting
  Navigate get navigate => _navigate;

  @visibleForTesting
  String Function() get currentRoute => _currentPath;

  String get loginUrl => '$baseUrl/oauth2/authorization/keycloak';

  /// O login é uma navegação de página, não uma chamada (AD-6 de segurança).
  /// Este é o do botão: a tela fica no histórico, para o Voltar alcançá-la
  /// quando o backend não responde.
  void goToLogin() => _navigate(loginUrl, replace: false);

  /// A rota guardada na ida ao login, que só é entregue uma vez.
  String? takeSavedRoute() {
    final route = _readSavedRoute();
    if (route != null) _saveRoute(null);
    return route;
  }

  Future<Me> getMe() => _fetchMe(loginOnExpiry: true);

  Future<Object?> get(String path) => _call(() => _request('GET', path));

  Future<Object?> post(String path, {Object? body}) =>
      _call(() => _request('POST', path, body));

  Future<Object?> put(String path, {Object? body}) =>
      _call(() => _request('PUT', path, body));

  Future<Object?> patch(String path, {Object? body}) =>
      _call(() => _request('PATCH', path, body));

  Future<Object?> delete(String path) => _call(() => _request('DELETE', path));

  /// POST multipart, remontado a partir dos bytes se precisar ser repetido.
  Future<Object?> upload(
    String path, {
    Map<String, String> fields = const {},
    required List<UploadFile> files,
  }) => _call(
    // Só o upload de importação tem o seu próprio corpo de erro.
    rejectsImports: path.startsWith('/api/imports'),
    () => http.MultipartRequest('POST', _uri(path))
      ..fields.addAll(fields)
      ..files.addAll([
        for (final file in files)
          http.MultipartFile.fromBytes(
            file.field,
            file.bytes,
            filename: file.filename,
          ),
      ]),
  );

  /// Encerra a sessão e recarrega o app (AD-12 de segurança). Sem sessão, já
  /// está encerrada, e a tela atual não é guardada: o próximo a entrar pode ser
  /// outra pessoa.
  Future<void> logout() async {
    try {
      await _call(() => _request('POST', '/api/logout'), loginOnExpiry: false);
    } on Unauthenticated {
      // Já não havia sessão, ou ela já é de outra pessoa, que segue logada.
    }
    _saveRoute(null);
    _navigate('/', replace: true);
  }

  Uri _uri(String path) => Uri.parse('$baseUrl$path');

  http.Request _request(String method, String path, [Object? body]) {
    final request = http.Request(method, _uri(path));
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.body = jsonEncode(body);
    }
    return request;
  }

  Future<Me> _fetchMe({required bool loginOnExpiry}) async {
    final response = await _send(
      () => _request('GET', '/api/me'),
      loginOnExpiry: loginOnExpiry,
    );
    if (response.statusCode != 200) throw ApiFailure.from(response);
    final me = Me.fromJson(_json(response) as Map<String, dynamic>);
    if (_username case final owner? when owner != me.username) {
      // Outra pessoa entrou por outra aba: nada é repetido em nome dela, e a
      // página recomeça com o nome e o menu certos. No Sair, quem a recarrega
      // é o próprio [logout].
      if (loginOnExpiry) {
        _saveRoute(null);
        _navigate('/', replace: true);
      }
      throw const Unauthenticated();
    }
    _username = me.username;
    _csrfToken = me.csrfToken;
    return me;
  }

  /// A requisição e o único retry que existe: o do token CSRF vencido (AD-9 de
  /// segurança). [build] monta uma requisição nova a cada tentativa.
  Future<Object?> _call(
    http.BaseRequest Function() build, {
    bool loginOnExpiry = true,
    bool rejectsImports = false,
  }) async {
    var response = await _send(build, loginOnExpiry: loginOnExpiry);
    if (response.statusCode == 403 &&
        ApiFailure.from(response).type == _invalidCsrf) {
      await _fetchMe(loginOnExpiry: loginOnExpiry);
      response = await _send(build, loginOnExpiry: loginOnExpiry);
    }
    if (response.statusCode < 200 || response.statusCode >= 300) {
      if (rejectsImports) {
        if (ImportRejection.tryFrom(response) case final rejection?) {
          throw rejection;
        }
      }
      throw ApiFailure.from(response);
    }
    return response.bodyBytes.isEmpty ? null : _json(response);
  }

  Future<http.Response> _send(
    http.BaseRequest Function() build, {
    required bool loginOnExpiry,
  }) async {
    final request = build();
    final token = _csrfToken;
    if (request.method != 'GET' && token != null) {
      request.headers[_csrfHeader] = token;
    }
    final response = await http.Response.fromStream(
      await _httpClient.send(request),
    );
    if (response.statusCode == 401) {
      if (loginOnExpiry) {
        _saveRoute(_currentPath());
        // A página sem sessão sai do histórico: o Voltar no login não cai nela.
        _navigate(loginUrl, replace: true);
      }
      throw const Unauthenticated();
    }
    _sessionRenewals.value++;
    return response;
  }

  Object? _json(http.Response response) =>
      jsonDecode(utf8.decode(response.bodyBytes));
}
