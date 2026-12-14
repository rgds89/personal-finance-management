package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Anotado, mas o proxy não intercepta método privado. */
@RestController
public class PrivateEndpoint {

	@GetMapping("/api/entries")
	@PreAuthorize("hasAuthority('transaction:read')")
	private String entries() {
		return "";
	}

}
