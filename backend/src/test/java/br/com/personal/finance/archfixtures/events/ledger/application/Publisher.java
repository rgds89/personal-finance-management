package br.com.personal.finance.archfixtures.events.ledger.application;

import org.springframework.context.ApplicationEventPublisher;

public class Publisher {

	void publish(ApplicationEventPublisher publisher) {
		publisher.publishEvent("lancamento");
	}

}
