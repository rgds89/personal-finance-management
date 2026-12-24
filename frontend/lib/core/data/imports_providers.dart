/// O envio de um extrato ou fatura: `POST /api/imports`.
library;

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../api/platform.dart';
import 'api_client_provider.dart';
import 'invalidation.dart';

export '../api/api_client.dart' show ImportRejection, Unauthenticated;
export '../api/platform.dart' show PickedFile;

/// O seletor de arquivo do navegador; os testes o trocam.
final filePickerProvider =
    Provider<Future<PickedFile?> Function({required String accept})>(
      (ref) => pickFile,
    );

/// Envia [file] para a conta [accountId]. O arquivo e a senha só existem em
/// memória (AD-11 de importação). Uma recusa lança [ImportRejection].
Future<void> sendImport(
  ProviderContainer container, {
  required int accountId,
  required PickedFile file,
  String? password,
}) => runMutation(
  MutationKey.importFile,
  () => container
      .read(apiClientProvider)
      .upload(
        '/api/imports',
        fields: {'accountId': '$accountId', 'password': ?password},
        files: [(field: 'file', filename: file.name, bytes: file.bytes)],
      ),
  container: container,
);
