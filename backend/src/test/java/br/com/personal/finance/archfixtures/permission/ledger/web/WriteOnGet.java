package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WriteOnGet {

	@GetMapping("/api/entries")
	@PreAuthorize("hasAuthority('cash:write')")
	public String entries() {
		return "";
	}

}
