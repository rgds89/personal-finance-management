package br.com.personal.finance.archfixtures.origin.ledger.api;

import br.com.personal.finance.archfixtures.origin.accounts.api.AccountsApi;

public interface ContractUsingModule {

	AccountsApi accounts();

}
