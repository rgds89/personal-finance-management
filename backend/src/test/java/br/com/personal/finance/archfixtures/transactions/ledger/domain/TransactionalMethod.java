package br.com.personal.finance.archfixtures.transactions.ledger.domain;

import jakarta.transaction.Transactional;

public class TransactionalMethod {

	@Transactional
	void save() {
	}

}
