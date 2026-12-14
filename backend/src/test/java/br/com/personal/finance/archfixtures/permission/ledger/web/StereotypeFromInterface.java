package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.web.bind.annotation.GetMapping;

public class StereotypeFromInterface implements ControllerContract {

	@GetMapping("/api/entries")
	public String entries() {
		return "";
	}

}
