package br.com.personal.finance.management.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Um plástico ou cartão virtual de uma conta de cartão. */
@Entity
@Table(name = "card")
public class Card extends Audited {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "account_id", nullable = false, updatable = false)
	private Account account;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "last_digits", nullable = false, length = 4)
	private String lastDigits;

	@Column(name = "member_id")
	private Long memberId;

	@Column(length = 60)
	private String label;

	protected Card() {
	}

	Card(Account account, String lastDigits, Long memberId, String label) {
		this.account = account;
		this.lastDigits = lastDigits;
		this.memberId = memberId;
		this.label = label;
	}

	public void changeLastDigits(String lastDigits) {
		this.lastDigits = lastDigits;
	}

	public void describe(Long memberId, String label) {
		this.memberId = memberId;
		this.label = label;
	}

	public Long getId() {
		return id;
	}

	public String getLastDigits() {
		return lastDigits;
	}

	public Long getMemberId() {
		return memberId;
	}

	public String getLabel() {
		return label;
	}

}
