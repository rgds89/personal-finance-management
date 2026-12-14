package br.com.personal.finance.archfixtures.springsecurity.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PrincipalInController {

	@GetMapping("/api/entries")
	@PreAuthorize("hasAuthority('transaction:read')")
	public String entries(@AuthenticationPrincipal Object principal) {
		return "";
	}

}
