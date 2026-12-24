package br.com.personal.finance.management.accounts.api;

import java.util.Set;

import br.com.personal.finance.management.kernel.ImportFormat;

/** O que da conta interessa a quem importa para ela. */
public record AccountSummary(Long id, boolean active, Set<ImportFormat> importFormats) {

	public AccountSummary {
		importFormats = Set.copyOf(importFormats);
	}

}
