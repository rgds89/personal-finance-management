package br.com.personal.finance.management.security.api;

import java.util.Map;

/**
 * Pré-cadastro do acesso ao app (AD-4 do spine de segurança). Só o {@code security} grava {@code app_user}; o
 * cadastro de membros pede a mudança por aqui, na transação dele (AD-3 do sistema).
 */
public interface AppUserRegistry {

	/** O username de cada membro que tem acesso ({@code app_user} ativo), por id do membro. */
	Map<Long, String> activeLogins();

	/**
	 * Informa, troca ou retira o login de um membro. Vazio retira. A recusa volta no resultado e nada é gravado; quem
	 * chama desfaz o resto da própria transação.
	 */
	MemberLoginResult changeLogin(Long memberId, String username);

}
