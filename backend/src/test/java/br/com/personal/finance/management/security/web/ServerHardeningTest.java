package br.com.personal.finance.management.security.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.servlet.ServletContext;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.endpoint.web.WebEndpointsSupplier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;

/**
 * O que só o servidor de verdade mostra (AD-5, AD-13): endereço em que escuta, limites da sessão, atributos do
 * cookie, a troca do ID da sessão no login e o que o Actuator expõe.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, LoginCallbackTest.StubKeycloak.class })
class ServerHardeningTest {

	@Autowired
	WebServerApplicationContext context;

	@Autowired
	ServletContext servletContext;

	@Autowired
	ServerProperties server;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	WebEndpointsSupplier webEndpoints;

	@Autowired
	Environment environment;

	@AfterEach
	void cleanTables() {
		this.jdbc.update("DELETE FROM user_login");
		this.jdbc.update("DELETE FROM app_user");
	}

	private HttpResponse<String> get(String path) throws IOException, InterruptedException {
		return get(path, null);
	}

	/** Sem seguir redirecionamento; {@code cookie} é o par {@code JSESSIONID=...}, quando há sessão. */
	private HttpResponse<String> get(String path, String cookie) throws IOException, InterruptedException {
		URI uri = URI.create("http://127.0.0.1:" + this.context.getWebServer().getPort() + path);
		HttpRequest.Builder request = HttpRequest.newBuilder(uri);
		if (cookie != null) {
			request.header("Cookie", cookie);
		}
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

	private HttpResponse<String> postWithToken(String path, String cookie, String csrf)
			throws IOException, InterruptedException {
		URI uri = URI.create("http://127.0.0.1:" + this.context.getWebServer().getPort() + path);
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(HttpRequest.newBuilder(uri)
				.header("Cookie", cookie)
				.header("X-XSRF-TOKEN", csrf)
				.POST(HttpRequest.BodyPublishers.noBody())
				.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

	private static String sessionCookie(HttpResponse<String> response) {
		return response.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
	}

	/** Faz o fluxo de login inteiro, a partir da sessão {@code cookie} se houver, e devolve o cookie do callback. */
	private String login(String cookie) throws IOException, InterruptedException {
		HttpResponse<String> authorization = get("/oauth2/authorization/keycloak", cookie);
		String before = cookie != null ? cookie : sessionCookie(authorization);
		var params = UriComponentsBuilder.fromUri(URI.create(authorization.headers().firstValue("Location").orElseThrow()))
			.build()
			.getQueryParams();
		Instant at = FixedClockConfiguration.NOW.atZone(FixedClockConfiguration.ZONE).toInstant();
		LoginCallbackTest.idTokenClaims = Map.of("iss", "http://localhost:8180/realms/finance", "sub", "sub-1", "aud",
				List.of("finance-bff"), "preferred_username", "roger-test", "nonce",
				UriUtils.decode(params.getFirst("nonce"), StandardCharsets.UTF_8), "iat", at, "exp", at.plusSeconds(300));

		HttpResponse<String> callback = get("/login/oauth2/code/keycloak?code=um-code&state=" + params.getFirst("state"),
				before);

		assertThat(callback.headers().firstValue("Location")).hasValue("http://localhost:3000");
		assertThat(sessionCookie(callback)).isNotEqualTo(before);
		return sessionCookie(callback);
	}

	private String csrfToken(String cookie) throws IOException, InterruptedException {
		HttpResponse<String> me = get("/api/me", cookie);
		assertThat(me.statusCode()).isEqualTo(200);
		return JsonPath.read(me.body(), "$.csrfToken");
	}

	@Test
	void everyLoginChangesTheSessionIdAndTheCsrfToken() throws Exception {
		String first = login(null);
		String firstToken = csrfToken(first);

		String second = login(first);

		assertThat(get("/api/me", first).statusCode()).isEqualTo(401);
		assertThat(csrfToken(second)).isNotEqualTo(firstToken);
	}

	/** Só o Tomcat mostra o que o navegador recebe: um único Set-Cookie que expira a sessão, e a sessão antiga morta. */
	@Test
	void logoutAnswers204WithOneExpiredSessionCookieAndTheOldSessionIsDead() throws Exception {
		String cookie = login(null);

		HttpResponse<String> logout = postWithToken("/api/logout", cookie, csrfToken(cookie));

		assertThat(logout.statusCode()).isEqualTo(204);
		assertThat(logout.body()).isEmpty();
		assertThat(logout.headers().firstValue("Location")).isEmpty();
		assertThat(logout.headers().allValues("Set-Cookie")).singleElement().satisfies(setCookie -> assertThat(setCookie)
			.startsWith("JSESSIONID=;")
			.contains("Max-Age=0")
			.contains("Path=/")
			.contains("HttpOnly")
			.contains("SameSite=Lax"));
		assertThat(get("/api/me", cookie).statusCode()).isEqualTo(401);
	}

	@Test
	void theServerListensOnlyOnTheLoopbackAddress() {
		TomcatWebServer web = (TomcatWebServer) this.context.getWebServer();

		assertThat((InetAddress) web.getTomcat().getConnector().getProperty("address"))
			.isEqualTo(InetAddress.ofLiteral("127.0.0.1"));
	}

	@Test
	void theSessionLastsThirtyIdleMinutesAndIsNeverWrittenToDisk() {
		assertThat(this.servletContext.getSessionTimeout()).isEqualTo(30);
		assertThat(this.server.getServlet().getSession().isPersistent()).isFalse();
		// Declarado, não herdado: o devtools, desligado nos testes, liga a persistência por padrão (AD-5).
		assertThat(this.environment.getProperty("server.servlet.session.persistent")).isEqualTo("false");
	}

	@Test
	void theSessionCookieIsHttpOnlyAndSameSiteLax() throws Exception {
		HttpResponse<String> response = get("/oauth2/authorization/keycloak");

		assertThat(response.headers().firstValue("Set-Cookie")).hasValueSatisfying(cookie -> assertThat(cookie)
			.startsWith("JSESSIONID=")
			.contains("HttpOnly")
			.contains("SameSite=Lax")
			.contains("Path=/")
			.doesNotContain("Secure"));
	}

	/** Só o servidor de verdade mostra o charset: sem declará-lo, o Tomcat escreve os acentos em ISO-8859-1. */
	@Test
	void theSecurityProblemOfTheFilterChainIsWrittenInUtf8() throws Exception {
		HttpResponse<String> response = get("/api/me");

		assertThat(response.headers().firstValue("Content-Type"))
			.hasValue("application/problem+json;charset=UTF-8");
		assertThat(response.body()).contains("Não autenticado");
	}

	@Test
	void actuatorExposesOnlyHealthWithoutDetails() throws Exception {
		assertThat(this.webEndpoints.getEndpoints()).extracting(endpoint -> endpoint.getEndpointId().toString())
			.containsExactly("health");
		assertThat(get("/actuator/health").body()).contains("\"UP\"").doesNotContain("components");
		assertThat(get("/actuator/env").statusCode()).isEqualTo(401);
		assertThat(get("/actuator").statusCode()).isEqualTo(401);
	}

}
