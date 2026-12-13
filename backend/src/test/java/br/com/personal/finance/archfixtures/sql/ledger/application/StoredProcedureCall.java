package br.com.personal.finance.archfixtures.sql.ledger.application;

import jakarta.persistence.EntityManager;

public class StoredProcedureCall {

	void run(EntityManager entityManager) {
		entityManager.createStoredProcedureQuery("fechar_mes");
	}

}
