package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReadOnPost {

	@PostMapping("/api/entries")
	@PreAuthorize("hasAuthority('transaction:read')")
	public void create() {
	}

}
