package br.com.personal.finance.archfixtures.sql.ledger.application;

import jakarta.persistence.EntityManager;

public class NativeThroughEntityManager {

	void run(EntityManager entityManager) {
		entityManager.createNativeQuery("SELECT 1");
	}

}
