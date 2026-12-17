package br.com.personal.finance.management.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;

/**
 * O {@code iss} do ID token é conferido contra o issuer configurado (AD-7). Usa o decoder de produção, sem stub:
 * a assinatura é validada contra um JWKS servido localmente pela URL interna, e só a troca do {@code code} pelo
 * token é substituída. Um ID token válido entra; com {@code iss} diferente, ou assinado por outra chave, não.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, IssuerValidationTest.StubTokenEndpoint.class })
class IssuerValidationTest {

	private static final String ISSUER = "http://localhost:8180/realms/finance";

	private static final String CALLBACK = "http://localhost:8383/login/oauth2/code/keycloak";

	private static final String KEY_ID = "chave-de-teste";

	private static final RSAKey SIGNING_KEY = generate(KEY_ID);

	private static final HttpServer JWKS = startJwksServer();

	/** O ID token que o "Keycloak" devolve na próxima troca de code. */
	static volatile String idToken;

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@DynamicPropertySource
	static void keycloakInternalUrl(DynamicPropertyRegistry registry) {
		registry.add("app.security.keycloak.internal-url", () -> "http://localhost:" + JWKS.getAddress().getPort());
	}

	@AfterAll
	static void stopJwks() {
		JWKS.stop(0);
	}

	@BeforeEach
	@AfterEach
	void cleanTables() {
		this.jdbc.update("DELETE FROM user_login");
		this.jdbc.update("DELETE FROM app_user");
	}

	@Test
	void anIdTokenWithTheConfiguredIssuerEntersAndIsLinked() throws Exception {
		MvcResult callback = login(ISSUER, SIGNING_KEY);

		assertThat(callback.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000");
		assertThat(this.jdbc.queryForObject("SELECT issuer FROM user_login", String.class)).isEqualTo(ISSUER);
	}

	@Test
	void anIdTokenWithAnotherIssuerIsRefusedWithNoSessionAndNothingCreated() throws Exception {
		MvcResult callback = login("http://localhost:8180/realms/outro", SIGNING_KEY);

		assertRefused(callback);
	}

	@Test
	void anIdTokenWithTheIssuerOfTheRealmWithATrailingSlashIsRefused() throws Exception {
		MvcResult callback = login(ISSUER + "/", SIGNING_KEY);

		assertRefused(callback);
	}

	@Test
	void anIdTokenSignedByAnotherKeyIsRefusedEvenWithTheRightIssuer() throws Exception {
		MvcResult callback = login(ISSUER, generate(KEY_ID));

		assertRefused(callback);
	}

	private void assertRefused(MvcResult callback) throws Exception {
		assertThat(callback.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000?login-erro=falha-login");
		this.mvc.perform(get("/api/me").session((MockHttpSession) callback.getRequest().getSession()))
			.andExpect(status().isUnauthorized());
		assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class)).isZero();
		assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM user_login", Integer.class)).isZero();
	}

	private MvcResult login(String issuer, RSAKey key) throws Exception {
		MockHttpSession session = new MockHttpSession();
		MvcResult authorization = this.mvc.perform(get("/oauth2/authorization/keycloak").session(session))
			.andExpect(status().isFound())
			.andReturn();
		var params = UriComponentsBuilder.fromUri(URI.create(authorization.getResponse().getHeader("Location")))
			.build()
			.getQueryParams();
		idToken = signedIdToken(issuer, key, UriUtils.decode(params.getFirst("nonce"), StandardCharsets.UTF_8));
		return this.mvc
			.perform(get(CALLBACK).param("code", "um-code")
				.param("state", UriUtils.decode(params.getFirst("state"), StandardCharsets.UTF_8))
				.session(session))
			.andReturn();
	}

	private static String signedIdToken(String issuer, RSAKey key, String nonce) throws JOSEException {
		Date now = new Date();
		JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(issuer)
			.subject("sub-" + UUID.randomUUID())
			.audience("finance-bff")
			.claim("preferred_username", "roger-test")
			.claim("nonce", nonce)
			.issueTime(now)
			.expirationTime(new Date(now.getTime() + 300_000))
			.build();
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
		jwt.sign(new RSASSASigner(key));
		return jwt.serialize();
	}

	private static RSAKey generate(String keyId) {
		try {
			return new RSAKeyGenerator(2048).keyID(keyId).generate();
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** O endpoint de JWKS do Keycloak, só com a chave pública de teste, na porta que o backend usa como URL interna. */
	private static HttpServer startJwksServer() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
			byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
			server.createContext("/realms/finance/protocol/openid-connect/certs", exchange -> {
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, body.length);
				exchange.getResponseBody().write(body);
				exchange.close();
			});
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class StubTokenEndpoint {

		@Bean
		OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> issuerTestTokenEndpoint() {
			return request -> OAuth2AccessTokenResponse.withToken("access-token")
				.tokenType(OAuth2AccessToken.TokenType.BEARER)
				.expiresIn(300)
				.scopes(Set.of("openid", "profile"))
				.additionalParameters(Map.of("id_token", idToken))
				.build();
		}

	}

}
