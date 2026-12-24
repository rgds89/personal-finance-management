package br.com.personal.finance.management.accounts.api;

import java.util.Set;

import br.com.personal.finance.management.kernel.ImportFormat;

/** A mudança que se quer fazer numa conta já criada, no que interessa a quem tem histórico dela. */
public record AccountChange(Long accountId, Set<ImportFormat> formatsBefore, Set<ImportFormat> formatsAfter,
		boolean openingBalanceChanged) {
}
