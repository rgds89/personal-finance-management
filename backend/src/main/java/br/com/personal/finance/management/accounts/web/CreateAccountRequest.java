package br.com.personal.finance.management.accounts.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import br.com.personal.finance.management.accounts.api.AccountType;
import br.com.personal.finance.management.accounts.api.ImportFormat;
import br.com.personal.finance.management.accounts.application.AccountData;
import br.com.personal.finance.management.accounts.application.Patch;

record CreateAccountRequest(
		@NotBlank(message = "Informe o nome.") @Size(max = 60, message = "Use até 60 caracteres.") String name,
		@NotNull(message = "Informe o tipo.") AccountType type,
		@Size(max = 60, message = "Use até 60 caracteres.") String institution, Long holderMemberId,
		@Size(max = 30, message = "Use até 30 caracteres.") String externalRef,
		@Pattern(regexp = Formats.AMOUNT, message = Formats.AMOUNT_MESSAGE) String openingBalance,
		LocalDate openingBalanceDate, Boolean emergencyReserve,
		@Min(value = 1, message = Formats.DAY_MESSAGE) @Max(value = 31, message = Formats.DAY_MESSAGE) Short closingDay,
		@Min(value = 1, message = Formats.DAY_MESSAGE) @Max(value = 31, message = Formats.DAY_MESSAGE) Short dueDay,
		@Pattern(regexp = Formats.POSITIVE_AMOUNT,
				message = Formats.POSITIVE_AMOUNT_MESSAGE) String creditLimit,
		Long paymentAccountId, Set<@NotNull ImportFormat> importFormats, List<@NotNull @Valid CardRequest> cards) {

	CreateAccountRequest {
		name = name == null ? null : name.strip();
	}

	AccountData toData() {
		return new AccountData(this.name, this.type, new Patch<>(this.institution),
				new Patch<>(this.holderMemberId), new Patch<>(this.externalRef),
				this.openingBalance == null ? null : new BigDecimal(this.openingBalance),
				new Patch<>(this.openingBalanceDate), this.emergencyReserve, new Patch<>(this.closingDay),
				new Patch<>(this.dueDay),
				new Patch<>(this.creditLimit == null ? null : new BigDecimal(this.creditLimit)),
				new Patch<>(this.paymentAccountId), this.importFormats,
				this.cards == null ? null : this.cards.stream().map(CardRequest::toData).toList(), null);
	}

}
