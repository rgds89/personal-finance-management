package br.com.personal.finance.archfixtures.permission.ledger.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** O Spring MVC atende método package-private. */
@RestController
public class PackagePrivateEndpoint {

	@GetMapping("/api/entries")
	String entries() {
		return "";
	}

}
