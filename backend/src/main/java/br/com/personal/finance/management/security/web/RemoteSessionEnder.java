package br.com.personal.finance.management.security.web;

/** Encerra a sessão do usuário no Keycloak por back-channel (AD-12). Implementada em {@code security.config}. */
public interface RemoteSessionEnder {

	/** Lança exceção se o Keycloak não confirmar; quem chama trata como aviso e segue com o logout local. */
	void end(String refreshToken);

}
