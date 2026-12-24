package br.com.personal.finance.management.security.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;

/**
 * O callback do login inteiro pela filter chain, sem Keycloak: só a troca do {@code code} por token e a
 * decodificação do ID token são substituídas (a validação do {@code iss}, do {@code aud} e da assinatura
 * fica de fora). O resto é o de produção: {@code LinkingOidcUserService}, o vínculo no MySQL, a sessão,
 * o redirecionamento e o {@code /api/me}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, LoginCallbackTest.StubKeycloak.class })
@ExtendWith(OutputCaptureExtension.class)
public class LoginCallbackTest {

	private static final String ISSUER = "http://localhost:8180/realms/finance";

	private static final String CALLBACK = "http://localhost:8383/login/oauth2/code/keycloak";

	/** O que o "Keycloak" devolve no ID token da próxima troca de code. */
	public static volatile Map<String, Object> idTokenClaims = Map.of();

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@BeforeEach
	@AfterEach
	void cleanTables() {
		StubKeycloak.ENDED.clear();
		jdbc.update("DELETE FROM user_login");
		jdbc.update("DELETE FROM app_user");
	}

	@Test
	void bootstrapLoginLinksCreatesTheSessionAndRedirectsToTheFront() throws Exception {
		MvcResult callback = login("sub-1", "roger-test");

		assertThat(callback.getResponse().getStatus()).isEqualTo(302);
		assertThat(callback.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT issuer FROM user_login", String.class)).isEqualTo(ISSUER);
		mvc.perform(get("/api/me").session(sessionOf(callback)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.username").value("roger-test"))
			.andExpect(jsonPath("$.appUserId").isNumber())
			.andExpect(jsonPath("$.memberId").doesNotExist());
	}

	@Test
	void theRefreshTokenOfTheLoginIsTheOneTheLogoutSendsToKeycloak() throws Exception {
		MockHttpSession session = sessionOf(login("sub-1", "roger-test"));
		String me = mvc.perform(get("/api/me").session(session)).andExpect(status().isOk()).andReturn()
			.getResponse()
			.getContentAsString();

		mvc.perform(post("/api/logout").session(session).header("X-XSRF-TOKEN", JsonPath.<String>read(me, "$.csrfToken")))
			.andExpect(status().isNoContent());

		assertThat(StubKeycloak.ENDED).containsExactly(StubKeycloak.REFRESH_TOKEN);
		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void secondLoginKeepsTheSameAppUserAndAnswersMeAgain() throws Exception {
		login("sub-1", "roger-test");

		MvcResult second = login("sub-1", "roger-test");

		assertThat(second.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_login", Integer.class)).isEqualTo(1);
		mvc.perform(get("/api/me").session(sessionOf(second))).andExpect(status().isOk());
	}

	@Test
	void inactiveUserGoesBackToTheFrontWithTheReasonAndNoSession(CapturedOutput output) throws Exception {
		login("sub-1", "roger-test");
		jdbc.update("UPDATE app_user SET active = FALSE");

		MvcResult callback = login("sub-1", "roger-test");

		assertThat(callback.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000?login-erro=usuario-inativo");
		mvc.perform(get("/api/me").session(sessionOf(callback))).andExpect(status().isUnauthorized());
		assertThat(output).contains("roger-test").contains("usuario-inativo");
	}

	@Test
	void unregisteredUserGoesBackToTheFrontWithTheReasonAndNothingIsCreated(CapturedOutput output) throws Exception {
		MvcResult callback = login("sub-9", "outra-pessoa");

		assertThat(callback.getResponse().getHeader("Location"))
			.isEqualTo("http://localhost:3000?login-erro=usuario-nao-cadastrado");
		mvc.perform(get("/api/me").session(sessionOf(callback))).andExpect(status().isUnauthorized());
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class)).isZero();
		assertThat(output).contains("outra-pessoa")
			.contains("usuario-nao-cadastrado")
			.contains("Falha no fluxo de login: LoginRejectedException (usuario-nao-cadastrado)");
	}

	@Test
	void realmUserWithoutAnAppUserIsRefusedWhileAnotherAppUserExists() throws Exception {
		login("sub-1", "roger-test");

		MvcResult callback = login("sub-9", "intrusa");

		assertThat(callback.getResponse().getHeader("Location"))
			.isEqualTo("http://localhost:3000?login-erro=usuario-nao-cadastrado");
		mvc.perform(get("/api/me").session(sessionOf(callback))).andExpect(status().isUnauthorized());
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_login", Integer.class)).isEqualTo(1);
	}

	@Test
	void preRegisteredAppUserIsLinkedOnTheFirstLoginAndEntersWithItsOwnLogin() throws Exception {
		login("sub-1", "roger-test");
		jdbc.update("INSERT INTO app_user (username, active, created_at, updated_at) VALUES ('thaisa-test', TRUE, ?, ?)",
				FixedClockConfiguration.NOW, FixedClockConfiguration.NOW);

		MvcResult callback = login("sub-t", "Thaisa-Test");

		assertThat(callback.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_login WHERE subject = 'sub-t'", Integer.class))
			.isEqualTo(1);
		mvc.perform(get("/api/me").session(sessionOf(callback)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.username").value("thaisa-test"));
	}

	@Test
	void preRegisteredButInactiveAppUserGoesBackWithTheInactiveReason() throws Exception {
		jdbc.update("INSERT INTO app_user (username, active, created_at, updated_at) VALUES ('thaisa-test', FALSE, ?, ?)",
				FixedClockConfiguration.NOW, FixedClockConfiguration.NOW);

		MvcResult callback = login("sub-t", "thaisa-test");

		assertThat(callback.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000?login-erro=usuario-inativo");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_login", Integer.class)).isZero();
	}

	@Test
	void anotherKeycloakAccountWithALinkedUsernameGetsTheGenericFailureAndCreatesNothing() throws Exception {
		login("sub-1", "roger-test");

		MvcResult callback = login("sub-other", "roger-test");

		assertThat(callback.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000?login-erro=falha-login");
		mvc.perform(get("/api/me").session(sessionOf(callback))).andExpect(status().isUnauthorized());
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_login", Integer.class)).isEqualTo(1);
	}

	@Test
	void aFailureOutsideTheLinkGoesBackWithTheGenericReason() throws Exception {
		MvcResult authorization = mvc.perform(get("/oauth2/authorization/keycloak")).andReturn();

		// Callback com state desconhecido: falha do fluxo, não do vínculo.
		MvcResult callback = mvc.perform(get(CALLBACK).param("code", "x").param("state", "desconhecido")
			.session(sessionOf(authorization))).andReturn();

		assertThat(callback.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000?login-erro=falha-login");
	}

	@Test
	void thePermissionsClaimOfTheIdTokenReachesMe() throws Exception {
		MvcResult callback = login("sub-1", "roger-test", new MockHttpSession(),
				List.of("transaction:read", "account:read", "titular", "ledger:delete"));

		mvc.perform(get("/api/me").session(sessionOf(callback)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.permissions", contains("account:read", "transaction:read")));
	}

	private MvcResult login(String subject, String username) throws Exception {
		return login(subject, username, new MockHttpSession(), List.of());
	}

	/** Abre a autorização (cria a requisição na sessão) e devolve o callback com um code qualquer. */
	private MvcResult login(String subject, String username, MockHttpSession session, List<String> permissions)
			throws Exception {
		MvcResult authorization = mvc.perform(get("/oauth2/authorization/keycloak").session(session))
			.andExpect(status().isFound())
			.andReturn();
		var params = UriComponentsBuilder.fromUri(URI.create(authorization.getResponse().getHeader("Location")))
			.build()
			.getQueryParams();
		Instant at = FixedClockConfiguration.NOW.atZone(FixedClockConfiguration.ZONE).toInstant();
		Map<String, Object> claims = new HashMap<>(Map.of("iss", ISSUER, "sub", subject, "aud", List.of("finance-bff"),
				"preferred_username", username, "nonce",
				UriUtils.decode(params.getFirst("nonce"), StandardCharsets.UTF_8), "iat", at, "exp", at.plusSeconds(300)));
		claims.put("permissions", permissions);
		idTokenClaims = claims;
		return mvc.perform(get(CALLBACK).param("code", "um-code").param("state", UriUtils.decode(params.getFirst("state"), StandardCharsets.UTF_8))
			.session(sessionOf(authorization))).andReturn();
	}

	private static MockHttpSession sessionOf(MvcResult result) {
		return (MockHttpSession) result.getRequest().getSession();
	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class StubKeycloak {

		static final String REFRESH_TOKEN = "refresh-from-login";

		/** Os refresh tokens que o logout mandou ao "Keycloak". */
		static final List<String> ENDED = new ArrayList<>();

		@Bean
		@Primary
		RemoteSessionEnder recordingSessionEnder() {
			return ENDED::add;
		}

		@Bean
		OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> stubTokenEndpoint() {
			return request -> OAuth2AccessTokenResponse.withToken("access-token")
				.tokenType(OAuth2AccessToken.TokenType.BEARER)
				.expiresIn(300)
				.refreshToken(REFRESH_TOKEN)
				.scopes(Set.of("openid", "profile"))
				.additionalParameters(Map.of("id_token", "id-token"))
				.build();
		}

		@Bean
		JwtDecoderFactory<ClientRegistration> stubIdTokenDecoder() {
			return registration -> token -> Jwt.withTokenValue(token)
				.header("alg", "none")
				.claims(claims -> claims.putAll(idTokenClaims))
				.build();
		}

	}

}
