package br.com.personal.finance.archfixtures.events.ledger.application;

import org.springframework.data.domain.DomainEvents;

public class DomainEventSource {

	@DomainEvents
	Object events() {
		return null;
	}

}
