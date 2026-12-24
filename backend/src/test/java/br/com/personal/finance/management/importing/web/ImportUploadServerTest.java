package br.com.personal.finance.management.importing.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.importing.SyntheticPdf;
import br.com.personal.finance.management.importing.extract.PdfTextExtractor;
import br.com.personal.finance.management.security.web.LoginCallbackTest;

/** O que só o Tomcat mostra no upload: o 413, o que vai a disco e o que vai para o log (AD-11 de importação). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, LoginCallbackTest.StubKeycloak.class })
@ExtendWith(OutputCaptureExtension.class)
class ImportUploadServerTest {

	private static final int MB = 1024 * 1024;

	private static final String BOUNDARY = "limite-do-teste";

	@TempDir
	static Path uploadDir;

	@DynamicPropertySource
	static void uploadLocation(DynamicPropertyRegistry registry) {
		registry.add("spring.servlet.multipart.location", uploadDir::toString);
	}

	@Autowired
	WebServerApplicationContext context;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoSpyBean
	PdfTextExtractor extractor;

	private final HttpClient client = HttpClient.newHttpClient();

	private String cookie;

	private String csrf;

	private long account;

	@BeforeEach
	void setUp() throws Exception {
		clean();
		login();
		this.jdbc.update("INSERT INTO account (name, type, active, created_at, updated_at) "
				+ "VALUES ('Corrente', 'CHECKING', TRUE, NOW(6), NOW(6))");
		this.account = this.jdbc.queryForObject("SELECT id FROM account", Long.class);
		this.jdbc.update("INSERT INTO account_import_format (account_id, format, file_type, created_at, updated_at) "
				+ "VALUES (?, 'ITAU_CHECKING_PDF', 'PDF', NOW(6), NOW(6))", this.account);
	}

	@AfterEach
	void clean() {
		for (String table : List.of("import_batch", "account_import_format", "account", "user_login", "app_user")) {
			this.jdbc.update("DELETE FROM " + table);
		}
	}

	@Test
	void aFileOverTheLimitAnswers413InTheImportFormat() throws Exception {
		for (int size : new int[] { 20 * MB + 1, 30 * MB }) {
			HttpResponse<String> response = upload(new byte[size], null);

			assertThat(response.statusCode()).isEqualTo(413);
			assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
					type -> assertThat(type).startsWith("application/json"));
			assertThat(JsonPath.<String>read(response.body(), "$.status")).isEqualTo("FAILED");
			assertThat(JsonPath.<String>read(response.body(), "$.errors[0].reason")).isEqualTo("O arquivo passa de 20 MB.");
		}
		assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM import_batch", Integer.class)).isZero();
	}

	@Test
	void aFileOfAlmostTheLimitNeverTouchesTheUploadDirectory() throws Exception {
		List<Path> duringTheRequest = new ArrayList<>();
		List<Integer> sizes = new ArrayList<>();
		doAnswer(invocation -> {
			sizes.add(invocation.<byte[]>getArgument(0).length);
			try (Stream<Path> files = Files.walk(uploadDir)) {
				files.filter(Files::isRegularFile).forEach(duringTheRequest::add);
			}
			return invocation.callRealMethod();
		}).when(this.extractor).extract(any(), any());
		byte[] file = new byte[20 * MB];
		System.arraycopy("%PDF-1.7".getBytes(StandardCharsets.US_ASCII), 0, file, 0, 8);

		assertThat(upload(file, null).statusCode()).isEqualTo(422);

		assertThat(sizes).containsExactly(20 * MB);
		assertThat(duringTheRequest).isEmpty();
	}

	@Test
	void thePasswordNeverReachesTheLogEvenInDebug(CapturedOutput output) throws Exception {
		LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
		logging.setLogLevel(LoggingSystem.ROOT_LOGGER_NAME, LogLevel.DEBUG);
		try {
			for (String library : List.of("org.apache.pdfbox", "org.apache.fontbox")) {
				assertThat(logging.getLoggerConfiguration(library).getEffectiveLevel()).isEqualTo(LogLevel.OFF);
			}
			byte[] pdf = SyntheticPdf.protectedBy("senha-4f9a1c", List.of("linha-secreta-8b2e"));

			assertThat(upload(pdf, "senha-errada-77d0").statusCode()).isEqualTo(422);
			assertThat(upload(pdf, "senha-4f9a1c").statusCode()).isEqualTo(422);
		}
		finally {
			logging.setLogLevel(LoggingSystem.ROOT_LOGGER_NAME, LogLevel.INFO);
		}

		assertThat(output).contains("DEBUG")
			.doesNotContain("senha-4f9a1c")
			.doesNotContain("senha-errada-77d0")
			.doesNotContain("linha-secreta-8b2e");
	}

	private HttpResponse<String> upload(byte[] file, String password) throws IOException, InterruptedException {
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		part(body, "name=\"accountId\"", String.valueOf(this.account).getBytes(StandardCharsets.UTF_8));
		if (password != null) {
			part(body, "name=\"password\"", password.getBytes(StandardCharsets.UTF_8));
		}
		part(body, "name=\"file\"; filename=\"extrato.pdf\"", file);
		body.write(("--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return this.client.send(HttpRequest.newBuilder(uri("/api/imports"))
			.header("Cookie", this.cookie)
			.header("X-XSRF-TOKEN", this.csrf)
			.header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
			.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
			.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static void part(ByteArrayOutputStream body, String disposition, byte[] content) throws IOException {
		body.write(("--" + BOUNDARY + "\r\nContent-Disposition: form-data; " + disposition + "\r\n\r\n")
			.getBytes(StandardCharsets.UTF_8));
		body.write(content);
		body.write("\r\n".getBytes(StandardCharsets.UTF_8));
	}

	private URI uri(String path) {
		return URI.create("http://127.0.0.1:" + this.context.getWebServer().getPort() + path);
	}

	private HttpResponse<String> get(String path, String session) throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path));
		if (session != null) {
			request.header("Cookie", session);
		}
		return this.client.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private void login() throws IOException, InterruptedException {
		HttpResponse<String> authorization = get("/oauth2/authorization/keycloak", null);
		String before = session(authorization);
		var params = UriComponentsBuilder.fromUri(URI.create(authorization.headers().firstValue("Location").orElseThrow()))
			.build()
			.getQueryParams();
		Instant at = FixedClockConfiguration.NOW.atZone(FixedClockConfiguration.ZONE).toInstant();
		LoginCallbackTest.idTokenClaims = Map.of("iss", "http://localhost:8180/realms/finance", "sub", "sub-1", "aud",
				List.of("finance-bff"), "preferred_username", "roger-test", "permissions", List.of("import:write"), "nonce",
				UriUtils.decode(params.getFirst("nonce"), StandardCharsets.UTF_8), "iat", at, "exp", at.plusSeconds(300));
		this.cookie = session(get("/login/oauth2/code/keycloak?code=um-code&state=" + params.getFirst("state"), before));
		this.csrf = JsonPath.read(get("/api/me", this.cookie).body(), "$.csrfToken");
	}

	private static String session(HttpResponse<String> response) {
		return response.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
	}

}
