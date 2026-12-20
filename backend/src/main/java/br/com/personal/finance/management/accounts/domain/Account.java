package br.com.personal.finance.management.accounts.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import br.com.personal.finance.management.accounts.api.AccountType;
import br.com.personal.finance.management.accounts.api.ImportFormat;

/** Conta, cartão, aplicação ou dinheiro vivo (modelo, 3.2). Não tem exclusão: desativar a tira dos seletores. */
@Entity
@Table(name = "account")
public class Account extends Audited {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 60)
	private String name;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, updatable = false, length = 30)
	private AccountType type;

	@Column(length = 60)
	private String institution;

	@Column(name = "holder_member_id")
	private Long holderMemberId;

	@Column(name = "external_ref", length = 30)
	private String externalRef;

	@Column(name = "opening_balance", nullable = false, precision = 15, scale = 2)
	private BigDecimal openingBalance = BigDecimal.ZERO.setScale(2);

	@Column(name = "opening_balance_date")
	private LocalDate openingBalanceDate;

	@Column(name = "is_emergency_reserve", nullable = false)
	private boolean emergencyReserve;

	@JdbcTypeCode(SqlTypes.TINYINT)
	@Column(name = "closing_day")
	private Short closingDay;

	@JdbcTypeCode(SqlTypes.TINYINT)
	@Column(name = "due_day")
	private Short dueDay;

	@Column(name = "credit_limit", precision = 15, scale = 2)
	private BigDecimal creditLimit;

	@Column(name = "payment_account_id")
	private Long paymentAccountId;

	@Column(nullable = false)
	private boolean active = true;

	@Version
	@Column(nullable = false)
	private Long version;

	@OneToMany(mappedBy = "account", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<AccountImportFormat> importFormats = new ArrayList<>();

	@OneToMany(mappedBy = "account", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	private List<Card> cards = new ArrayList<>();

	protected Account() {
	}

	public Account(String name, AccountType type) {
		this.name = name;
		this.type = type;
	}

	public void rename(String name) {
		this.name = name;
	}

	public void setInstitution(String institution) {
		this.institution = institution;
	}

	public void setHolderMemberId(Long holderMemberId) {
		this.holderMemberId = holderMemberId;
	}

	public void setExternalRef(String externalRef) {
		this.externalRef = externalRef;
	}

	public void setOpeningBalance(BigDecimal openingBalance) {
		this.openingBalance = openingBalance.setScale(2, RoundingMode.UNNECESSARY);
	}

	public void setOpeningBalanceDate(LocalDate openingBalanceDate) {
		this.openingBalanceDate = openingBalanceDate;
	}

	public void setEmergencyReserve(boolean emergencyReserve) {
		this.emergencyReserve = emergencyReserve;
	}

	public void setClosingDay(Short closingDay) {
		this.closingDay = closingDay;
	}

	public void setDueDay(Short dueDay) {
		this.dueDay = dueDay;
	}

	public void setCreditLimit(BigDecimal creditLimit) {
		this.creditLimit = creditLimit == null ? null : creditLimit.setScale(2, RoundingMode.UNNECESSARY);
	}

	public void setPaymentAccountId(Long paymentAccountId) {
		this.paymentAccountId = paymentAccountId;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public Set<ImportFormat> formats() {
		Set<ImportFormat> formats = EnumSet.noneOf(ImportFormat.class);
		this.importFormats.forEach(accepted -> formats.add(accepted.getFormat()));
		return formats;
	}

	/** Tira os formatos que não estão em {@code wanted}. */
	public void keepOnlyFormats(Set<ImportFormat> wanted) {
		this.importFormats.removeIf(accepted -> !wanted.contains(accepted.getFormat()));
	}

	public void acceptFormats(Set<ImportFormat> wanted) {
		Set<ImportFormat> current = formats();
		wanted.stream()
			.filter(format -> !current.contains(format))
			.forEach(format -> this.importFormats.add(new AccountImportFormat(this, format)));
	}

	public Card addCard(String lastDigits, Long memberId, String label) {
		Card card = new Card(this, lastDigits, memberId, label);
		this.cards.add(card);
		return card;
	}

	/** Apaga os cartões cujo id não está em {@code ids}. */
	public void keepOnlyCards(Set<Long> ids) {
		this.cards.removeIf(card -> !ids.contains(card.getId()));
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public AccountType getType() {
		return type;
	}

	public String getInstitution() {
		return institution;
	}

	public Long getHolderMemberId() {
		return holderMemberId;
	}

	public String getExternalRef() {
		return externalRef;
	}

	public BigDecimal getOpeningBalance() {
		return openingBalance;
	}

	public LocalDate getOpeningBalanceDate() {
		return openingBalanceDate;
	}

	public boolean isEmergencyReserve() {
		return emergencyReserve;
	}

	public Short getClosingDay() {
		return closingDay;
	}

	public Short getDueDay() {
		return dueDay;
	}

	public BigDecimal getCreditLimit() {
		return creditLimit;
	}

	public Long getPaymentAccountId() {
		return paymentAccountId;
	}

	public boolean isActive() {
		return active;
	}

	public Long getVersion() {
		return version;
	}

	public List<Card> getCards() {
		return List.copyOf(cards);
	}

}
