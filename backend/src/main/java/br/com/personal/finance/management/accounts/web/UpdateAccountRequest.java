package br.com.personal.finance.management.accounts.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import br.com.personal.finance.management.accounts.api.AccountType;
import br.com.personal.finance.management.accounts.api.ImportFormat;
import br.com.personal.finance.management.accounts.application.AccountData;
import br.com.personal.finance.management.accounts.application.Patch;

/**
 * PATCH parcial. É classe, e não record, para separar o campo ausente, que não muda, do {@code null}, que limpa o
 * campo opcional: o setter só é chamado para o que veio no corpo.
 */
class UpdateAccountRequest {

	private final Set<String> present = new HashSet<>();

	@NotNull(message = "Informe a versão.")
	private Long version;

	@Size(min = 1, max = 60, message = "O nome tem de 1 a 60 caracteres.")
	private String name;

	private AccountType type;

	@Size(max = 60, message = "Use até 60 caracteres.")
	private String institution;

	private Long holderMemberId;

	@Size(max = 30, message = "Use até 30 caracteres.")
	private String externalRef;

	@Pattern(regexp = Formats.AMOUNT, message = Formats.AMOUNT_MESSAGE)
	private String openingBalance;

	private LocalDate openingBalanceDate;

	private Boolean emergencyReserve;

	@Min(value = 1, message = Formats.DAY_MESSAGE)
	@Max(value = 31, message = Formats.DAY_MESSAGE)
	private Short closingDay;

	@Min(value = 1, message = Formats.DAY_MESSAGE)
	@Max(value = 31, message = Formats.DAY_MESSAGE)
	private Short dueDay;

	@Pattern(regexp = Formats.POSITIVE_AMOUNT, message = Formats.POSITIVE_AMOUNT_MESSAGE)
	private String creditLimit;

	private Long paymentAccountId;

	private Set<@NotNull ImportFormat> importFormats;

	private List<@NotNull @Valid CardRequest> cards;

	private Boolean active;

	public void setVersion(Long version) {
		this.version = version;
	}

	public void setName(String name) {
		this.name = name == null ? null : name.strip();
	}

	public void setType(AccountType type) {
		this.type = type;
	}

	public void setInstitution(String institution) {
		this.institution = institution;
		this.present.add("institution");
	}

	public void setHolderMemberId(Long holderMemberId) {
		this.holderMemberId = holderMemberId;
		this.present.add("holderMemberId");
	}

	public void setExternalRef(String externalRef) {
		this.externalRef = externalRef;
		this.present.add("externalRef");
	}

	public void setOpeningBalance(String openingBalance) {
		this.openingBalance = openingBalance;
	}

	public void setOpeningBalanceDate(LocalDate openingBalanceDate) {
		this.openingBalanceDate = openingBalanceDate;
		this.present.add("openingBalanceDate");
	}

	public void setEmergencyReserve(Boolean emergencyReserve) {
		this.emergencyReserve = emergencyReserve;
	}

	public void setClosingDay(Short closingDay) {
		this.closingDay = closingDay;
		this.present.add("closingDay");
	}

	public void setDueDay(Short dueDay) {
		this.dueDay = dueDay;
		this.present.add("dueDay");
	}

	public void setCreditLimit(String creditLimit) {
		this.creditLimit = creditLimit;
		this.present.add("creditLimit");
	}

	public void setPaymentAccountId(Long paymentAccountId) {
		this.paymentAccountId = paymentAccountId;
		this.present.add("paymentAccountId");
	}

	public void setImportFormats(Set<ImportFormat> importFormats) {
		this.importFormats = importFormats;
	}

	public void setCards(List<CardRequest> cards) {
		this.cards = cards;
	}

	public void setActive(Boolean active) {
		this.active = active;
	}

	long version() {
		return this.version;
	}

	AccountData toData() {
		return new AccountData(this.name, this.type, patch("institution", this.institution),
				patch("holderMemberId", this.holderMemberId), patch("externalRef", this.externalRef),
				this.openingBalance == null ? null : new BigDecimal(this.openingBalance),
				patch("openingBalanceDate", this.openingBalanceDate), this.emergencyReserve,
				patch("closingDay", this.closingDay), patch("dueDay", this.dueDay),
				patch("creditLimit", this.creditLimit == null ? null : new BigDecimal(this.creditLimit)),
				patch("paymentAccountId", this.paymentAccountId), this.importFormats,
				this.cards == null ? null : this.cards.stream().map(CardRequest::toData).toList(), this.active);
	}

	private <T> Patch<T> patch(String field, T value) {
		return this.present.contains(field) ? new Patch<>(value) : null;
	}

}
