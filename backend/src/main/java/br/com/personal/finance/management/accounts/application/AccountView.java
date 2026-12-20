package br.com.personal.finance.management.accounts.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import br.com.personal.finance.management.accounts.api.AccountType;
import br.com.personal.finance.management.accounts.api.ImportFormat;

/** A conta como sai do {@code application}. */
public record AccountView(Long id, String name, AccountType type, String institution, Long holderMemberId,
		String externalRef, BigDecimal openingBalance, LocalDate openingBalanceDate, boolean emergencyReserve,
		Short closingDay, Short dueDay, BigDecimal creditLimit, Long paymentAccountId,
		List<ImportFormat> importFormats, List<CardView> cards, boolean active, Long version) {

	public record CardView(Long id, String lastDigits, Long memberId, String label) {
	}

}
