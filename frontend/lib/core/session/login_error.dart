/// A microcopy de cada `?login-erro=` (catálogo do EXPERIENCE.md).
library;

/// O nome de quem libera o acesso, do `.env` no build (AD-12). Nenhum nome
/// pessoal fica no código.
const ownerDisplayName = String.fromEnvironment('OWNER_DISPLAY_NAME');

/// O motivo de qualquer falha que não seja de cadastro.
const loginFailedReason = 'falha-login';

/// Motivo desconhecido ou vazio vale como [loginFailedReason].
String loginErrorMessage(String reason, {String owner = ownerDisplayName}) {
  final who = owner.trim().isEmpty ? 'titular' : owner.trim();
  return switch (reason) {
    'usuario-nao-cadastrado' =>
      'Seu usuário ainda não tem acesso ao app. Peça ao $who para liberar.',
    'usuario-inativo' => 'Seu acesso está desativado. Fale com o $who.',
    _ => 'Não foi possível entrar. Tente de novo.',
  };
}
