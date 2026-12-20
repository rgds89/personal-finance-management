package br.com.personal.finance.management.accounts.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import br.com.personal.finance.management.accounts.api.AccountType;
import br.com.personal.finance.management.accounts.api.ImportFormat;
import br.com.personal.finance.management.accounts.application.AccountView;

/** Dinheiro vai como texto decimal com duas casas (AD-6 do sistema). */
record AccountResponse(Long id, String name, AccountType type, String institution, Long holderMemberId,
		String externalRef, String openingBalance, LocalDate openingBalanceDate, boolean emergencyReserve,
		Short closingDay, Short dueDay, String creditLimit, Long paymentAccountId, List<ImportFormat> importFormats,
		List<CardResponse> cards, boolean active, Long version) {

	record CardResponse(Long id, String lastDigits, Long memberId, String label) {
	}

	static AccountResponse from(AccountView account) {
		return new AccountResponse(account.id(), account.name(), account.type(), account.institution(),
				account.holderMemberId(), account.externalRef(), amount(account.openingBalance()),
				account.openingBalanceDate(), account.emergencyReserve(), account.closingDay(), account.dueDay(),
				amount(account.creditLimit()), account.paymentAccountId(), account.importFormats(),
				account.cards()
					.stream()
					.map(card -> new CardResponse(card.id(), card.lastDigits(), card.memberId(), card.label()))
					.toList(),
				account.active(), account.version());
	}

	private static String amount(BigDecimal value) {
		return value == null ? null : value.toPlainString();
	}

}
