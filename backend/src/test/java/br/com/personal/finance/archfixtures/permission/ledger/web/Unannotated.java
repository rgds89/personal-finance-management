package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class Unannotated {

	@GetMapping("/api/entries")
	public String entries() {
		return "";
	}

}
