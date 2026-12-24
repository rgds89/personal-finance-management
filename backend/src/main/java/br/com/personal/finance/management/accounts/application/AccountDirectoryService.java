package br.com.personal.finance.management.accounts.application;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.personal.finance.management.accounts.api.AccountDirectory;
import br.com.personal.finance.management.accounts.api.AccountSummary;
import br.com.personal.finance.management.accounts.domain.AccountRepository;

@Service
class AccountDirectoryService implements AccountDirectory {

	private final AccountRepository accounts;

	AccountDirectoryService(AccountRepository accounts) {
		this.accounts = accounts;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<AccountSummary> find(Long id) {
		return this.accounts.findById(id)
			.map(account -> new AccountSummary(account.getId(), account.isActive(), account.formats()));
	}

}
