package br.com.personal.finance.archfixtures.sql.ledger.application;

import org.hibernate.Session;

public class NativeMutation {

	void run(Session session) {
		session.createNativeMutationQuery("DELETE FROM account");
	}

}
