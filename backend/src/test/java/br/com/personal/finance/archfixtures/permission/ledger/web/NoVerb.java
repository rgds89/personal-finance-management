package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NoVerb {

	@RequestMapping("/api/entries")
	@PreAuthorize("hasAuthority('cash:write')")
	public void create() {
	}

}
