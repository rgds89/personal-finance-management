package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.web.bind.annotation.GetMapping;

abstract class EndpointBase {

	@GetMapping("/api/entries")
	String entries() {
		return "";
	}

}
