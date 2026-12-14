package br.com.personal.finance.archfixtures.springsecurity.ledger.application;

import org.springframework.security.core.context.SecurityContextHolder;

public class SecurityContextInDomain {

	public Object principal() {
		return SecurityContextHolder.getContext().getAuthentication().getPrincipal();
	}

}
