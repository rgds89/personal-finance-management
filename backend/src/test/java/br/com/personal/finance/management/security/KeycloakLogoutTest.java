package br.com.personal.finance.management.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

/**
 * O logout por {@code refresh_token} contra o Keycloak 26.8.2 de verdade (AD-12, questão aberta do spine): o realm
 * versionado é importado com o segredo e um usuário só na cópia do teste. O refresh token vale antes do logout e
 * deixa de valer depois, o que prova que a sessão do realm foi encerrada e não só a do app.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
class KeycloakLogoutTest {

	/** Com caracteres que a codificação de formulário altera: sem ela no Basic, o logout falha e o teste quebra. */
	private static final String CLIENT_SECRET = "s3gr+d/o=&%x y";

	private static final String PASSWORD = "senha-de-teste";

	private static final GenericContainer<?> KEYCLOAK = new GenericContainer<>("quay.io/keycloak/keycloak:26.8.2")
		.withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
		.withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
		.withCopyToContainer(Transferable.of(testRealm()), "/opt/keycloak/data/import/realm-finance.json")
		.withCommand("start-dev", "--import-realm")
		.withExposedPorts(8080)
		.waitingFor(Wait.forHttp("/realms/finance").forPort(8080).withStartupTimeout(Duration.ofMinutes(3)));

	static {
		KEYCLOAK.start();
	}

	private final HttpClient http = HttpClient.newHttpClient();

	@Autowired
	MockMvc mvc;

	@Autowired
	OAuth2AuthorizedClientRepository authorizedClients;

	@Autowired
	ClientRegistrationRepository registrations;

	@DynamicPropertySource
	static void keycloak(DynamicPropertyRegistry registry) {
		registry.add("app.security.keycloak.internal-url", KeycloakLogoutTest::baseUrl);
		registry.add("app.security.keycloak.client-secret", () -> CLIENT_SECRET);
	}

	@AfterAll
	static void stopKeycloak() {
		KEYCLOAK.stop();
	}

	private static String baseUrl() {
		return "http://" + KEYCLOAK.getHost() + ":" + KEYCLOAK.getMappedPort(8080);
	}

	/** O realm versionado com o segredo do client, o fluxo por senha (só para o teste obter tokens) e um usuário. */
	private static byte[] testRealm() {
		try {
			String realm = Files.readString(locateRealm(), StandardCharsets.UTF_8);
			String user = """
					"users": [{
					  "username": "roger-test", "enabled": true, "emailVerified": true,
					  "firstName": "Roger", "lastName": "Teste", "email": "roger-test@example.com",
					  "credentials": [{"type": "password", "value": "%s", "temporary": false}],
					  "clientRoles": {"finance-bff": ["titular"]}
					}],
					"clients": [""".formatted(PASSWORD);
			return replaceOnce(replaceOnce(replaceOnce(realm, "$(env:REALM_CLIENT_SECRET)", CLIENT_SECRET),
					"\"directAccessGrantsEnabled\": false", "\"directAccessGrantsEnabled\": true"), "\"clients\": [", user)
				.getBytes(StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static String replaceOnce(String text, String target, String replacement) {
		int first = text.indexOf(target);
		if (first < 0 || text.indexOf(target, first + 1) >= 0) {
			throw new IllegalStateException("O trecho precisa aparecer exatamente uma vez no realm: " + target);
		}
		return text.replace(target, replacement);
	}

	private static Path locateRealm() {
		for (String candidate : new String[] { "../docker/keycloak/realm-finance.json",
				"docker/keycloak/realm-finance.json" }) {
			Path path = Path.of(candidate);
			if (Files.exists(path)) {
				return path;
			}
		}
		throw new IllegalStateException("docker/keycloak/realm-finance.json não encontrado");
	}

	private HttpResponse<String> tokenRequest(Map<String, String> form) throws IOException, InterruptedException {
		String body = form.entrySet()
			.stream()
			.map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
			.collect(Collectors.joining("&"));
		return this.http.send(HttpRequest.newBuilder(URI.create(baseUrl() + "/realms/finance/protocol/openid-connect/token"))
			.header("Content-Type", "application/x-www-form-urlencoded")
			.POST(HttpRequest.BodyPublishers.ofString(body))
			.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> refresh(String refreshToken) throws IOException, InterruptedException {
		return tokenRequest(Map.of("grant_type", "refresh_token", "client_id", "finance-bff", "client_secret",
				CLIENT_SECRET, "refresh_token", refreshToken));
	}

	@Test
	void logoutEndsTheRealmSessionSoTheRefreshTokenStopsWorking() throws Exception {
		HttpResponse<String> login = tokenRequest(Map.of("grant_type", "password", "client_id", "finance-bff",
				"client_secret", CLIENT_SECRET, "username", "roger-test", "password", PASSWORD, "scope", "openid"));
		assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
		String refreshToken = JsonPath.read(login.body(), "$.refresh_token");
		assertThat(refresh(refreshToken).statusCode()).as("o refresh token vale antes do logout").isEqualTo(200);
		MockHttpSession session = new MockHttpSession();
		storeClient(session, refreshToken);
		String csrf = JsonPath.read(this.mvc.perform(get("/api/me").session(session).with(login()))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.csrfToken");

		this.mvc.perform(post("/api/logout").session(session).with(login()).header("X-XSRF-TOKEN", csrf))
			.andExpect(status().isNoContent());

		assertThat(session.isInvalid()).isTrue();
		HttpResponse<String> after = refresh(refreshToken);
		assertThat(after.statusCode()).as(after.body()).isEqualTo(400);
		assertThat((String) JsonPath.read(after.body(), "$.error")).isEqualTo("invalid_grant");
	}

	private static org.springframework.test.web.servlet.request.RequestPostProcessor login() {
		Instant now = Instant.parse("2026-12-13T12:00:00Z");
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-1", "preferred_username", "roger-test"));
		return oidcLogin().oidcUser(new AppOidcUser(List.of(new SimpleGrantedAuthority("member:read")), token, null,
				new LinkedUser(7L, "roger-test", null)));
	}

	private void storeClient(MockHttpSession session, String refreshToken) {
		Instant now = Instant.now();
		OAuth2AuthorizedClient client = new OAuth2AuthorizedClient(this.registrations.findByRegistrationId("keycloak"),
				"roger-test", new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access", now, now.plusSeconds(60)),
				new OAuth2RefreshToken(refreshToken, now));
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setSession(session);
		this.authorizedClients.saveAuthorizedClient(client, new TestingAuthenticationToken("roger-test", "n"), request,
				new MockHttpServletResponse());
	}

}
