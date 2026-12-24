package br.com.personal.finance.management.importing.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.importing.SyntheticPdf;
import br.com.personal.finance.management.importing.extract.PdfTextExtractor;
import br.com.personal.finance.management.platform.api.Job;
import br.com.personal.finance.management.platform.api.JobStage;
import br.com.personal.finance.management.platform.api.JobTrigger;
import br.com.personal.finance.management.platform.api.WriteGate;
import br.com.personal.finance.management.security.api.Permission;
import br.com.personal.finance.management.security.application.IdentityLinkService;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

/** {@code /api/imports} contra o MySQL, sem {@code @Transactional}: o que vale é o que ficou no banco. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
class ImportApiTest {

	private static final byte[] OFX = "OFXHEADER:100\n<OFX></OFX>".getBytes(StandardCharsets.US_ASCII);

	private static final byte[] PDF = SyntheticPdf.of(List.of("Extrato de teste"));

	private static final String NO_READER = "O app ainda não lê este formato de arquivo.";

	@Autowired
	MockMvc mvc;

	@Autowired
	IdentityLinkService identity;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	WriteGate writeGate;

	@Autowired
	List<Job> jobs;

	@MockitoSpyBean
	PdfTextExtractor extractor;

	private LinkedUser user;

	private long account;

	@BeforeEach
	void setUp() {
		clean();
		this.user = this.identity.link("http://localhost:8180/realms/finance", "sub-titular", "roger-test",
				"roger-test");
		this.account = account("Corrente", true, "ITAU_CHECKING_PDF", "ITAU_CHECKING_OFX");
	}

	@AfterEach
	void clean() {
		for (String table : List.of("account_day_owner", "import_line", "import_batch", "account_import_format",
				"account", "user_login")) {
			this.jdbc.update("DELETE FROM " + table);
		}
		this.jdbc.update("UPDATE app_user SET created_by_user_id = NULL, updated_by_user_id = NULL");
		this.jdbc.update("DELETE FROM app_user");
	}

	@Test
	void aPdfAndAnOfxTheAccountAcceptsLeaveAFailedBatchBecauseThereIsNoReader() throws Exception {
		refused(send(this.account, "extrato de março.pdf", PDF, null), NO_READER, true);
		refused(send(this.account, "extrato.ofx", OFX, null), NO_READER, true);

		assertThat(batches()).extracting(row -> row.get("status"), row -> row.get("file_format"),
				row -> row.get("file_name"), row -> row.get("lines_total"), row -> row.get("error_message"))
			.containsExactly(
					org.assertj.core.groups.Tuple.tuple("FAILED", "ITAU_CHECKING_PDF", "extrato de março.pdf", 1,
							NO_READER),
					org.assertj.core.groups.Tuple.tuple("FAILED", "ITAU_CHECKING_OFX", "extrato.ofx", 0, NO_READER));
		Map<String, Object> pdf = batches().getFirst();
		assertThat(pdf).containsEntry("file_sha256", sha256(PDF))
			.containsEntry("file_size_bytes", PDF.length)
			.containsEntry("parser_version", "sem-leitor+pdfbox@3.0.8")
			.containsEntry("imported_by_user_id", this.user.appUserId())
			.containsEntry("created_by_user_id", this.user.appUserId())
			.containsEntry("started_at", FixedClockConfiguration.NOW)
			.containsEntry("finished_at", FixedClockConfiguration.NOW);
	}

	@Test
	void theFileOfAFailedBatchIsProcessedAgain() throws Exception {
		send(this.account, "a.pdf", PDF, null);
		refused(send(this.account, "a.pdf", PDF, null), NO_READER, true);

		assertThat(batches()).hasSize(2);
	}

	@Test
	void anUnknownAnInactiveAndAFormatlessAccountAreRefusedWithoutABatch() throws Exception {
		refused(send(999_999, "a.pdf", PDF, null), "Conta não encontrada.", false);
		refused(send(account("Velha", false, "ITAU_CHECKING_PDF"), "a.pdf", PDF, null), "A conta está desativada.",
				false);
		refused(send(account("Carteira", true), "a.pdf", PDF, null),
				"A conta não tem formato de importação cadastrado.", false);

		assertThat(batches()).isEmpty();
	}

	@Test
	void anUnknownTypeAndATypeOutsideTheFormatsAreRefusedWithoutABatch() throws Exception {
		refused(send(this.account, "a.csv", "data;valor".getBytes(StandardCharsets.US_ASCII), null),
				"O arquivo não é um PDF nem um OFX.", false);
		refused(send(account("Só OFX", true, "ITAU_CHECKING_OFX"), "a.pdf", PDF, null),
				"A conta não aceita arquivo PDF.", false);

		assertThat(batches()).isEmpty();
	}

	@Test
	void aCompletedOrRecentlyProcessingFileIsRefusedOnlyForItsAccount() throws Exception {
		batch(this.account, sha256(PDF), "COMPLETED", FixedClockConfiguration.NOW.minusDays(30));
		batch(this.account, sha256(OFX), "PROCESSING", FixedClockConfiguration.NOW.minusMinutes(9));

		refused(send(this.account, "a.pdf", PDF, null), "Este arquivo já foi importado.", false);
		refused(send(this.account, "a.ofx", OFX, null), "Este arquivo já foi importado.", false);
		assertThat(batches()).hasSize(2);
		refused(send(account("Outra", true, "ITAU_CHECKING_PDF"), "a.pdf", PDF, null), NO_READER, true);
	}

	@Test
	void aBusyGateAnswers409WithoutABatch() throws Exception {
		try (WriteGate.Permit permit = this.writeGate.acquire()) {
			send(this.account, "a.pdf", PDF, null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.errors[0].reason")
					.value("Já tem uma importação em andamento. Espere ela terminar."))
				.andExpect(jsonPath("$.batchId").doesNotExist());
		}

		assertThat(batches()).isEmpty();
		refused(send(this.account, "a.pdf", PDF, null), NO_READER, true);
	}

	@Test
	void passwordAndReadingFailuresAreRecorded() throws Exception {
		byte[] protectedPdf = SyntheticPdf.protectedBy("segredo", List.of("Fatura"));

		refused(send(this.account, "c6.pdf", protectedPdf, null), "O PDF é protegido por senha. Informe a senha.",
				true);
		refused(send(this.account, "c6.pdf", protectedPdf, "errada"), "Senha incorreta.", true);
		refused(send(this.account, "c6.pdf", protectedPdf, "segredo"), NO_READER, true);
		refused(send(this.account, "x.pdf", "%PDF-1.7 lixo".getBytes(StandardCharsets.US_ASCII), null),
				"Não foi possível ler o PDF: o arquivo está corrompido.", true);
		refused(send(this.account, "y.pdf", SyntheticPdf.of(List.of()), null), "O PDF não tem texto para ler.", true);

		assertThat(batches()).hasSize(5).allSatisfy(row -> assertThat(row).containsEntry("status", "FAILED"));
	}

	@Test
	void anExceptionInTheExtractionIsRecordedAndFreesTheGate(CapturedOutput output) throws Exception {
		doThrow(new IllegalStateException("texto do arquivo")).when(this.extractor).extract(any(), any());

		refused(send(this.account, "a.pdf", PDF, null), "Erro interno ao ler o arquivo.", true);

		assertThat(batches()).singleElement().satisfies(row -> assertThat(row).containsEntry("status", "FAILED"));
		try (WriteGate.Permit permit = this.writeGate.tryAcquire().orElseThrow()) {
			assertThat(permit).isNotNull();
		}
		assertThat(output).contains("IllegalStateException").doesNotContain("texto do arquivo");
	}

	@Test
	void anErrorInTheExtractionIsRecordedToo() throws Exception {
		doThrow(new NoClassDefFoundError("org/bouncycastle/Ausente")).when(this.extractor).extract(any(), any());

		refused(send(this.account, "a.pdf", PDF, null), "Erro interno ao ler o arquivo.", true);

		assertThat(batches()).singleElement().satisfies(row -> assertThat(row).containsEntry("status", "FAILED"));
	}

	@Test
	void aFailureThatCannotBeRecordedAnswers500WithoutABatchId() throws Exception {
		// A versão muda por fora durante a leitura, e a gravação do FAILED falha.
		doAnswer(invocation -> {
			this.jdbc.update("UPDATE import_batch SET version = version + 1");
			return invocation.callRealMethod();
		}).when(this.extractor).extract(any(), any());

		send(this.account, "a.pdf", PDF, null).andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.status").value("FAILED"))
			.andExpect(jsonPath("$.errors[0].reason").value(NO_READER))
			.andExpect(jsonPath("$.batchId").doesNotExist());

		assertThat(batches()).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("status", "PROCESSING"));
		try (WriteGate.Permit permit = this.writeGate.tryAcquire().orElseThrow()) {
			assertThat(permit).isNotNull();
		}
	}

	@Test
	void anUnexpectedErrorAnswers500InTheImportFormat() throws Exception {
		doThrow(new IllegalStateException("fora da leitura")).when(this.extractor).version();

		send(this.account, "a.pdf", PDF, null).andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.status").value("FAILED"))
			.andExpect(jsonPath("$.errors[0].reason").value("Algo deu errado. Tente de novo."))
			.andExpect(jsonPath("$.batchId").doesNotExist());

		assertThat(batches()).isEmpty();
	}

	@Test
	void aLongFileNameIsCutByCodePointAndABlankOneGetsADefault() throws Exception {
		send(this.account, "\uD83D\uDCC4".repeat(300), PDF, null);
		send(this.account, " ", PDF, null);

		assertThat(batches()).extracting(row -> row.get("file_name"))
			.containsExactly("\uD83D\uDCC4".repeat(255), "arquivo");
	}

	@Test
	void anIncompleteUploadAnswersInTheImportFormat() throws Exception {
		perform(multipart("/api/imports").param("accountId", "1"), Permission.IMPORT_WRITE)
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.status").value("FAILED"))
			.andExpect(jsonPath("$.errors[0].reason").value("Escolha a conta e o arquivo."));
	}

	@Test
	void withoutImportWriteTheUploadIs403() throws Exception {
		perform(upload(this.account, "a.pdf", PDF, null), Permission.IMPORT_READ).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.type").value("urn:pfm:auth:sem-permissao"));

		assertThat(batches()).isEmpty();
	}

	@Test
	void theStartupTurnsOnlyAnOldProcessingBatchIntoFailed() {
		batch(this.account, "a".repeat(64), "PROCESSING", FixedClockConfiguration.NOW.minusMinutes(11));
		batch(this.account, "b".repeat(64), "PROCESSING", FixedClockConfiguration.NOW.minusMinutes(9));
		Job job = this.jobs.stream().filter(it -> it.stage() == JobStage.IMPORTING).findFirst().orElseThrow();

		job.run(JobTrigger.DAILY);
		assertThat(batches()).extracting(row -> row.get("status")).containsExactly("PROCESSING", "PROCESSING");

		job.run(JobTrigger.STARTUP);
		assertThat(batches()).extracting(row -> row.get("status"), row -> row.get("error_message"))
			.containsExactly(org.assertj.core.groups.Tuple.tuple("FAILED", "importação interrompida"),
					org.assertj.core.groups.Tuple.tuple("PROCESSING", null));
	}

	private static String sha256(byte[] file) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file));
	}

	private long account(String name, boolean active, String... formats) {
		this.jdbc.update("INSERT INTO account (name, type, active, created_at, updated_at) "
				+ "VALUES (?, 'CHECKING', ?, NOW(6), NOW(6))", name, active);
		long id = this.jdbc.queryForObject("SELECT id FROM account WHERE name = ?", Long.class, name);
		for (String format : formats) {
			this.jdbc.update("INSERT INTO account_import_format (account_id, format, file_type, created_at, updated_at) "
					+ "VALUES (?, ?, ?, NOW(6), NOW(6))", id, format, format.substring(format.length() - 3));
		}
		return id;
	}

	private void batch(long accountId, String sha256, String status, LocalDateTime startedAt) {
		this.jdbc.update("INSERT INTO import_batch (account_id, file_format, file_name, file_sha256, parser_version, "
				+ "status, imported_by_user_id, started_at, created_at, updated_at) "
				+ "VALUES (?, 'ITAU_CHECKING_PDF', 'x', ?, 'x', ?, ?, ?, NOW(6), NOW(6))", accountId, sha256, status,
				this.user.appUserId(), startedAt);
	}

	private List<Map<String, Object>> batches() {
		return this.jdbc.queryForList("SELECT * FROM import_batch ORDER BY id");
	}

	private void refused(ResultActions result, String reason, boolean recorded) throws Exception {
		result.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.status").value("FAILED"))
			.andExpect(jsonPath("$.errors[0].level").value(1))
			.andExpect(jsonPath("$.errors[0].reason").value(reason))
			.andExpect(jsonPath("$.errors[0].page").doesNotExist())
			.andExpect(jsonPath("$.warnings").isEmpty())
			.andExpect(recorded ? jsonPath("$.batchId").isNumber() : jsonPath("$.batchId").doesNotExist());
	}

	private static MockMultipartHttpServletRequestBuilder upload(long accountId, String name, byte[] file,
			String password) {
		MockMultipartHttpServletRequestBuilder request = multipart("/api/imports")
			.file(new MockMultipartFile("file", name, null, file));
		request.param("accountId", String.valueOf(accountId));
		if (password != null) {
			request.param("password", password);
		}
		return request;
	}

	private ResultActions send(long accountId, String name, byte[] file, String password) throws Exception {
		return perform(upload(accountId, name, file, password), Permission.IMPORT_WRITE);
	}

	private ResultActions perform(MockMultipartHttpServletRequestBuilder request, Permission permission)
			throws Exception {
		OidcIdToken idToken = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60),
				Map.of("sub", "sub-titular", "preferred_username", "roger-test"));
		AppOidcUser principal = new AppOidcUser(List.of(new SimpleGrantedAuthority(permission.value())), idToken, null,
				this.user);
		return this.mvc.perform(request.with(oidcLogin().oidcUser(principal)).with(csrf().asHeader()));
	}

}
