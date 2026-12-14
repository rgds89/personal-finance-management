package br.com.personal.finance.archfixtures.compliant.ledger.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SecuredEntries {

	@GetMapping("/api/entries")
	@PreAuthorize("hasAuthority('transaction:read')")
	String entries() {
		return format();
	}

	@PostMapping("/api/entries")
	@PreAuthorize("hasAuthority('cash:write')")
	void create() {
	}

	@PutMapping("/api/entries/category")
	@PreAuthorize("hasAuthority('classification:write')")
	void classify() {
	}

	@PatchMapping("/api/entries/adjustment")
	@PreAuthorize("hasAuthority('adjustment:write')")
	void adjust() {
	}

	@DeleteMapping("/api/entries")
	@PreAuthorize("hasAuthority('cash:write')")
	void remove() {
	}

	private String format() {
		return "";
	}

}
