package br.com.personal.finance.archfixtures.events.ledger.application;

import org.springframework.context.ApplicationContext;

public class ContextPublisher {

	void publish(ApplicationContext context) {
		context.publishEvent("lancamento");
	}

}
