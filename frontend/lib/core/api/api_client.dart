/// O único caminho até `/api` (AD-12).
library;

import 'dart:convert';

import 'package:flutter/foundation.dart' show visibleForTesting;
import 'package:http/http.dart' as http;

import 'me.dart';
import 'platform.dart';

/// A URL do backend, igual a `app.backend-url`.
const apiBaseUrl = String.fromEnvironment(
  'API_BASE_URL',
  defaultValue: 'http://localhost:8383',
);

/// 401: não há sessão e a página já está indo para o login.
final class Unauthenticated implements Exception {
  const Unauthenticated();

  @override
  String toString() => 'Sem sessão';
}

final class ApiFailure implements Exception {
  const ApiFailure(this.statusCode);

  final int statusCode;

  @override
  String toString() => 'A API respondeu $statusCode';
}

/// Sai do app para [url]; com [replace], a página atual sai do histórico.
typedef Navigate = void Function(String url, {required bool replace});

class ApiClient {
  ApiClient({
    required this._httpClient,
    required this._navigate,
    this.baseUrl = apiBaseUrl,
  });

  /// O cliente do app no navegador.
  factory ApiClient.platform() =>
      ApiClient(httpClient: createHttpClient(), navigate: navigateTo);

  final http.Client _httpClient;
  final Navigate _navigate;
  final String baseUrl;

  /// Para o teste no Chrome conferir o que [ApiClient.platform] montou.
  @visibleForTesting
  http.Client get httpClient => _httpClient;

  @visibleForTesting
  Navigate get navigate => _navigate;

  String get loginUrl => '$baseUrl/oauth2/authorization/keycloak';

  /// O login é uma navegação de página, não uma chamada (AD-6 de segurança).
  /// Este é o do botão: a tela fica no histórico, para o Voltar alcançá-la
  /// quando o backend não responde.
  void goToLogin() => _navigate(loginUrl, replace: false);

  Future<Me> getMe() async {
    final response = await _httpClient.get(Uri.parse('$baseUrl/api/me'));
    if (response.statusCode == 401) {
      // A página sem sessão sai do histórico: o Voltar no login não cai nela.
      _navigate(loginUrl, replace: true);
      throw const Unauthenticated();
    }
    if (response.statusCode != 200) throw ApiFailure(response.statusCode);
    return Me.fromJson(
      jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>,
    );
  }
}
