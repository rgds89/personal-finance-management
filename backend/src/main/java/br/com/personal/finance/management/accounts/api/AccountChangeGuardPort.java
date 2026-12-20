package br.com.personal.finance.management.accounts.api;

import java.util.Optional;

/**
 * Porta para cima (AD-1 do sistema): quem guarda o histórico da conta pode recusar a mudança de formatos ou de saldo
 * de abertura (AD-23 e AD-24 de importação). O {@code accounts} consulta todas as implementações; no E1 não há
 * nenhuma.
 */
public interface AccountChangeGuardPort {

	/** @return o motivo da recusa, em português para o usuário, ou vazio quando a mudança pode ser feita */
	Optional<String> refusal(AccountChange change);

}
