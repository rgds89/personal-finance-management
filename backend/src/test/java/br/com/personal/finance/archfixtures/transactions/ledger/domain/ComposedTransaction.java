package br.com.personal.finance.archfixtures.transactions.ledger.domain;

import br.com.personal.finance.archfixtures.transactions.ledger.application.WriteTransaction;

public class ComposedTransaction {

	@WriteTransaction
	void save() {
	}

}
