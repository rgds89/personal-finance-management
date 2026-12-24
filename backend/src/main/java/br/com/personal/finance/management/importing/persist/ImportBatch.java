package br.com.personal.finance.management.importing.persist;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import br.com.personal.finance.management.kernel.ImportFormat;

/**
 * Uma tentativa de importação (modelo, 3.3). Do arquivo, só o nome, o tamanho e o hash. As colunas de período,
 * cobertura, contadores por destino e conciliação entram com quem as grava.
 */
@Entity
@Table(name = "import_batch")
public class ImportBatch extends Audited {

	private static final int FILE_NAME_LENGTH = 255;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "account_id", nullable = false, updatable = false)
	private Long accountId;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "file_format", nullable = false, updatable = false, length = 30)
	private ImportFormat fileFormat;

	@Column(name = "file_name", nullable = false, updatable = false, length = FILE_NAME_LENGTH)
	private String fileName;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "file_sha256", nullable = false, updatable = false, length = 64)
	private String fileSha256;

	@Column(name = "file_size_bytes", updatable = false)
	private Integer fileSizeBytes;

	@Column(name = "parser_version", nullable = false, length = 60)
	private String parserVersion;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 30)
	private ImportStatus status = ImportStatus.PROCESSING;

	@Column(name = "error_message", columnDefinition = "text")
	private String errorMessage;

	@Column(name = "lines_total", nullable = false)
	private int linesTotal;

	@Column(name = "imported_by_user_id", nullable = false, updatable = false)
	private Long importedByUserId;

	@Column(name = "started_at")
	private LocalDateTime startedAt;

	@Column(name = "finished_at")
	private LocalDateTime finishedAt;

	@Version
	@Column(nullable = false)
	private Long version;

	protected ImportBatch() {
	}

	/** Nasce {@code PROCESSING} (AD-20 de importação). Um nome maior que a coluna é cortado. */
	public ImportBatch(Long accountId, ImportFormat fileFormat, String fileName, String fileSha256, int fileSizeBytes,
			String parserVersion, Long importedByUserId, LocalDateTime startedAt) {
		this.accountId = accountId;
		this.fileFormat = fileFormat;
		this.fileName = fileName.codePointCount(0, fileName.length()) <= FILE_NAME_LENGTH ? fileName
				: fileName.substring(0, fileName.offsetByCodePoints(0, FILE_NAME_LENGTH));
		this.fileSha256 = fileSha256;
		this.fileSizeBytes = fileSizeBytes;
		this.parserVersion = parserVersion;
		this.importedByUserId = importedByUserId;
		this.startedAt = startedAt;
	}

	public void fail(String reason, int linesTotal, LocalDateTime finishedAt) {
		this.status = ImportStatus.FAILED;
		this.errorMessage = reason;
		this.linesTotal = linesTotal;
		this.finishedAt = finishedAt;
	}

	public Long getId() {
		return id;
	}

}
