package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** O código nunca verifica perfil. */
@RestController
public class RoleCheck {

	@GetMapping("/api/entries")
	@PreAuthorize("hasRole('titular')")
	public String entries() {
		return "";
	}

}
