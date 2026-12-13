package br.com.personal.finance.archfixtures.events.platform;

import org.springframework.transaction.event.TransactionalEventListener;

public class CommitListener {

	@TransactionalEventListener
	void on(String event) {
	}

}
