package br.com.personal.finance.management.accounts.api;

import java.util.Optional;

/** A leitura de uma conta por quem está acima do {@code accounts} (AD-1 do sistema). */
public interface AccountDirectory {

	Optional<AccountSummary> find(Long id);

}
