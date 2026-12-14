package br.com.personal.finance.archfixtures.compliant.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/** O verbo declarado na classe vale para os métodos. */
@RestController
@RequestMapping(path = "/api/statement", method = RequestMethod.GET)
public class ReadOnlyEntries {

	@RequestMapping("/entries")
	@PreAuthorize("hasAuthority('transaction:read')")
	String entries() {
		return "";
	}

}
