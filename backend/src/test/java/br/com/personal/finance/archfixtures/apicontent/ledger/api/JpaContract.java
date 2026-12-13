package br.com.personal.finance.archfixtures.apicontent.ledger.api;

import jakarta.persistence.EntityManager;

public record JpaContract(EntityManager entityManager) {
}
