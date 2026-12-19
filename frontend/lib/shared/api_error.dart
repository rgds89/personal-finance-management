import 'package:material_ui/material_ui.dart';

import '../core/api/api_failure.dart';

/// O `detail` do backend; sem ele, o texto do front (AD-7).
String apiErrorMessage(Object error) => switch (error) {
  ApiFailure(:final detail?) => detail,
  _ => 'Não foi possível concluir. Tente de novo.',
};

/// Mostra a falha de uma ação. No 401 a página já está indo para o login.
void showApiError(BuildContext context, Object error) {
  if (error is Unauthenticated) return;
  ScaffoldMessenger.of(context)
      .showSnackBar(SnackBar(content: Text(apiErrorMessage(error))));
}
