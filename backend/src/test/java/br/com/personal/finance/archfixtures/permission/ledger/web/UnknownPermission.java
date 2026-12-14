package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UnknownPermission {

	@GetMapping("/api/entries")
	@PreAuthorize("hasAuthority('ledger:delete')")
	public String entries() {
		return "";
	}

}
