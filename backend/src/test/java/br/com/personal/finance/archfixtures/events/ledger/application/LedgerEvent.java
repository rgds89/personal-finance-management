package br.com.personal.finance.archfixtures.events.ledger.application;

import org.springframework.context.ApplicationEvent;

public class LedgerEvent extends ApplicationEvent {

	public LedgerEvent(Object source) {
		super(source);
	}

}
