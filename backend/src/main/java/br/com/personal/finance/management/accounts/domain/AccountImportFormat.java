package br.com.personal.finance.management.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import br.com.personal.finance.management.accounts.api.FileType;
import br.com.personal.finance.management.accounts.api.ImportFormat;

/** Um formato que a conta aceita. A UK por {@code file_type} deixa no máximo um por tipo de arquivo. */
@Entity
@Table(name = "account_import_format")
public class AccountImportFormat extends Audited {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "account_id", nullable = false, updatable = false)
	private Account account;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, updatable = false, length = 30)
	private ImportFormat format;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "file_type", nullable = false, updatable = false, length = 10)
	private FileType fileType;

	protected AccountImportFormat() {
	}

	AccountImportFormat(Account account, ImportFormat format) {
		this.account = account;
		this.format = format;
		this.fileType = format.fileType();
	}

	ImportFormat getFormat() {
		return format;
	}

}
