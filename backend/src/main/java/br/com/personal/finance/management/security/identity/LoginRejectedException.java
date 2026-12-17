package br.com.personal.finance.management.security.identity;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/**
 * Falha de vínculo no callback do login (AD-4): nenhuma sessão autenticada é criada.
 * O motivo é um dos valores de {@code login-erro} do AD-4 e só vai para o log (a mensagem não
 * diz se o usuário existe).
 */
public class LoginRejectedException extends OAuth2AuthenticationException {

	public static final String USER_NOT_REGISTERED = "usuario-nao-cadastrado";

	public static final String USER_INACTIVE = "usuario-inativo";

	/** Qualquer outra falha de vínculo, como um username já ligado a outro {@code sub} (AD-4, passo 4). */
	public static final String LOGIN_FAILED = "falha-login";

	private final String username;

	public LoginRejectedException(String reason, String username) {
		super(new OAuth2Error(reason));
		this.username = username;
	}

	public String reason() {
		return getError().getErrorCode();
	}

	public String username() {
		return username;
	}

}
