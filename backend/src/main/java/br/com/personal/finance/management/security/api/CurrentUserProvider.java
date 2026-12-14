package br.com.personal.finance.management.security.api;

import java.util.Optional;

/** O usuário corrente, lido só da sessão (AD-11). Vazio fora de uma requisição autenticada (job, subida). */
public interface CurrentUserProvider {

	Optional<CurrentUser> currentUser();

}
