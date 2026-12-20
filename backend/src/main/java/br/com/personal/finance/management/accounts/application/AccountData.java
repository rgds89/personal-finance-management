package br.com.personal.finance.management.accounts.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import br.com.personal.finance.management.accounts.api.AccountType;
import br.com.personal.finance.management.accounts.api.ImportFormat;

/** O que se quer numa conta, nova ou já criada. Componente nulo não muda; {@code cards} é a lista completa. */
public record AccountData(String name, AccountType type, Patch<String> institution, Patch<Long> holderMemberId,
		Patch<String> externalRef, BigDecimal openingBalance, Patch<LocalDate> openingBalanceDate,
		Boolean emergencyReserve, Patch<Short> closingDay, Patch<Short> dueDay, Patch<BigDecimal> creditLimit,
		Patch<Long> paymentAccountId, Set<ImportFormat> importFormats, List<CardData> cards, Boolean active) {
}
