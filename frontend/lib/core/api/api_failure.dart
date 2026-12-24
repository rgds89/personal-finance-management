/// Os erros da API (AD-7 do spine de sistema).
library;

import 'dart:convert';

import 'package:http/http.dart' as http;

/// Não há sessão para esta página: 401, ou ela passou a ser de outra pessoa.
final class Unauthenticated implements Exception {
  const Unauthenticated();

  @override
  String toString() => 'Sem sessão';
}

typedef FieldError = ({String field, String message});

/// Resposta de erro. Só um `application/problem+json` traz [type], [detail] e
/// [errors]; o [detail] já vem em português para quem usa o app.
final class ApiFailure implements Exception {
  const ApiFailure(
    this.statusCode, {
    this.type,
    this.detail,
    this.errors = const [],
  });

  /// Quem decide o formato é o `Content-Type`, não o status.
  factory ApiFailure.from(http.Response response) {
    final contentType = response.headers['content-type'] ?? '';
    if (!contentType.toLowerCase().startsWith('application/problem+json')) {
      return ApiFailure(response.statusCode);
    }
    try {
      final json = jsonDecode(utf8.decode(response.bodyBytes));
      if (json case final Map<String, dynamic> problem) {
        return ApiFailure(
          response.statusCode,
          type: _text(problem['type']),
          detail: _text(problem['detail']),
          errors: [
            if (problem['errors'] case final List<dynamic> errors)
              for (final error in errors)
                if (error case {
                  'field': final String field,
                  'message': final String message,
                })
                  (field: field, message: message),
          ],
        );
      }
    } on FormatException {
      // Corpo que não é JSON: vale como resposta sem ProblemDetail.
    }
    return ApiFailure(response.statusCode);
  }

  static String? _text(Object? value) =>
      value is String && value.isNotEmpty ? value : null;

  final int statusCode;
  final String? type;
  final String? detail;
  final List<FieldError> errors;

  @override
  String toString() => 'A API respondeu $statusCode';
}

/// A recusa de uma importação (AD-7 de importação): o corpo é o da importação,
/// em `application/json`, e não um `ProblemDetail`.
final class ImportRejection implements Exception {
  const ImportRejection(this.statusCode, {this.batchId, required this.reasons});

  /// Nulo quando a resposta não é uma recusa de importação.
  static ImportRejection? tryFrom(http.Response response) {
    final contentType = response.headers['content-type'] ?? '';
    if (!contentType.toLowerCase().startsWith('application/json')) return null;
    try {
      if (jsonDecode(utf8.decode(response.bodyBytes))
          case {'status': 'FAILED', 'errors': final List<dynamic> errors} &&
              final Map<String, dynamic> body) {
        final reasons = [
          for (final error in errors)
            if (error case {'reason': final String reason}) reason,
        ];
        if (reasons.isEmpty) return null;
        return ImportRejection(
          response.statusCode,
          batchId: body['batchId'] as int?,
          reasons: reasons,
        );
      }
    } on FormatException {
      // Corpo que não é JSON.
    }
    return null;
  }

  final int statusCode;

  /// Presente quando a tentativa ficou registrada no histórico.
  final int? batchId;
  final List<String> reasons;

  @override
  String toString() => 'Importação recusada ($statusCode)';
}
