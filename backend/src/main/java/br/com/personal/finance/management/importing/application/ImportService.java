package br.com.personal.finance.management.importing.application;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import br.com.personal.finance.management.accounts.api.AccountDirectory;
import br.com.personal.finance.management.accounts.api.AccountSummary;
import br.com.personal.finance.management.importing.application.ImportRejectedException.Kind;
import br.com.personal.finance.management.importing.extract.ExtractionException;
import br.com.personal.finance.management.importing.extract.FileSignature;
import br.com.personal.finance.management.importing.extract.PdfTextExtractor;
import br.com.personal.finance.management.importing.persist.ImportBatch;
import br.com.personal.finance.management.importing.persist.ImportBatchRepository;
import br.com.personal.finance.management.kernel.FileType;
import br.com.personal.finance.management.kernel.ImportFormat;
import br.com.personal.finance.management.platform.api.WriteGate;
import br.com.personal.finance.management.security.api.CurrentUserProvider;

/**
 * Uma tentativa de importação (AD-20 de importação). Não é {@code @Transactional}: o {@code PROCESSING} e o
 * {@code FAILED} são gravados cada um na própria transação curta, a do repositório, e a leitura do arquivo fica
 * fora das duas. A ordem das checagens é: conta, portão, hash, assinatura, tentativa, extração.
 */
@Service
public class ImportService {

	private static final Logger log = LoggerFactory.getLogger(ImportService.class);

	/** Um {@code PROCESSING} mais velho que isto foi abandonado. */
	static final Duration STUCK_AFTER = Duration.ofMinutes(10);

	private static final String NO_READER = "O app ainda não lê este formato de arquivo.";

	private final AccountDirectory accounts;

	private final ImportBatchRepository batches;

	private final PdfTextExtractor pdf;

	private final WriteGate writeGate;

	private final CurrentUserProvider currentUser;

	private final Clock clock;

	ImportService(AccountDirectory accounts, ImportBatchRepository batches, PdfTextExtractor pdf, WriteGate writeGate,
			CurrentUserProvider currentUser, Clock clock) {
		this.accounts = accounts;
		this.batches = batches;
		this.pdf = pdf;
		this.writeGate = writeGate;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Sem leitor, toda importação termina em recusa.
	 * @param file os bytes, que não são guardados
	 * @param password nula quando não informada
	 * @throws ImportRejectedException sempre, com o motivo
	 */
	public void importFile(Long accountId, String fileName, byte[] file, String password) {
		AccountSummary account = this.accounts.find(accountId).orElseThrow(() -> refused("Conta não encontrada."));
		if (!account.active()) {
			throw refused("A conta está desativada.");
		}
		if (account.importFormats().isEmpty()) {
			throw refused("A conta não tem formato de importação cadastrado.");
		}
		try (WriteGate.Permit permit = this.writeGate.tryAcquire()
			.orElseThrow(() -> new ImportRejectedException(Kind.BUSY, null,
					"Já tem uma importação em andamento. Espere ela terminar."))) {
			attempt(account, fileName, file, password);
		}
	}

	private void attempt(AccountSummary account, String fileName, byte[] file, String password) {
		String sha256 = sha256(file);
		if (this.batches.blocksNewImport(account.id(), sha256, now().minus(STUCK_AFTER))) {
			throw refused("Este arquivo já foi importado.");
		}
		FileType type = FileSignature.of(file).orElseThrow(() -> refused("O arquivo não é um PDF nem um OFX."));
		ImportFormat format = account.importFormats()
			.stream()
			.filter(accepted -> accepted.fileType() == type)
			.findFirst()
			.orElseThrow(() -> refused("A conta não aceita arquivo " + type + "."));
		String parser = type == FileType.PDF ? "sem-leitor+" + this.pdf.version() : "sem-leitor";
		ImportBatch batch = this.batches.saveAndFlush(new ImportBatch(account.id(), format, fileName, sha256,
				file.length, parser, this.currentUser.currentUser().orElseThrow().appUserId(), now()));
		int lines = 0;
		String reason = NO_READER;
		try {
			if (type == FileType.PDF) {
				lines = this.pdf.extract(file, password).lines().size();
			}
		}
		catch (ExtractionException e) {
			reason = switch (e.reason()) {
				case PASSWORD_REQUIRED -> "O PDF é protegido por senha. Informe a senha.";
				case WRONG_PASSWORD -> "Senha incorreta.";
				case CORRUPTED -> "Não foi possível ler o PDF: o arquivo está corrompido.";
				case NO_TEXT -> "O PDF não tem texto para ler.";
			};
		}
		catch (Exception | Error e) {
			// Sem a mensagem da exceção: ela pode trazer texto do arquivo (AD-11).
			log.error("Erro interno na importação {}: {} em {}", batch.getId(), e.getClass().getName(),
					Arrays.stream(e.getStackTrace()).limit(20).toList());
			reason = "Erro interno ao ler o arquivo.";
		}
		fail(batch, reason, lines);
	}

	private void fail(ImportBatch batch, String reason, int lines) {
		Long id = batch.getId();
		batch.fail(reason, lines, now());
		try {
			this.batches.saveAndFlush(batch);
		}
		catch (RuntimeException e) {
			log.error("A falha da importação {} não foi registrada", id, e);
			throw new ImportRejectedException(Kind.NOT_RECORDED, null, reason);
		}
		throw new ImportRejectedException(Kind.REFUSED, id, reason);
	}

	private LocalDateTime now() {
		return LocalDateTime.now(this.clock);
	}

	private static ImportRejectedException refused(String reason) {
		return new ImportRejectedException(Kind.REFUSED, null, reason);
	}

	private static String sha256(byte[] file) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

}
