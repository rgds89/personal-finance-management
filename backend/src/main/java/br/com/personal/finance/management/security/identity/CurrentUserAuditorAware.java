package br.com.personal.finance.management.security.identity;

import java.util.Optional;

import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Component;

import br.com.personal.finance.management.security.api.CurrentUser;
import br.com.personal.finance.management.security.api.CurrentUserProvider;

/**
 * Autor das gravações (AD-3): o id do {@code app_user} da sessão, nunca a entidade. Sem usuário na execução
 * (migration, job, tarefa de subida, bootstrap do login) devolve vazio: na inserção a coluna fica nula; numa
 * atualização o Spring Data não escreve o autor e {@code updated_by_user_id} mantém o valor anterior.
 */
@Component
class CurrentUserAuditorAware implements AuditorAware<Long> {

	private final CurrentUserProvider currentUsers;

	CurrentUserAuditorAware(CurrentUserProvider currentUsers) {
		this.currentUsers = currentUsers;
	}

	@Override
	public Optional<Long> getCurrentAuditor() {
		return this.currentUsers.currentUser().map(CurrentUser::appUserId);
	}

}
