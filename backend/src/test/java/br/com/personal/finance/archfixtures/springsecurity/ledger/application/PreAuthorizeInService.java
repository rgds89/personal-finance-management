package br.com.personal.finance.archfixtures.springsecurity.ledger.application;

import org.springframework.security.access.prepost.PreAuthorize;

/** A anotação só é aceita em controller. */
public class PreAuthorizeInService {

	@PreAuthorize("hasAuthority('transaction:read')")
	public void read() {
	}

}
