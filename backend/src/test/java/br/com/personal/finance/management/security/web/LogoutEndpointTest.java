package br.com.personal.finance.management.security.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

/** {@code POST /api/logout} pela filter chain (AD-12), com o back-channel do Keycloak substituído por um registro. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, LogoutEndpointTest.RecordingEnder.class })
@ExtendWith(OutputCaptureExtension.class)
class LogoutEndpointTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	OAuth2AuthorizedClientRepository authorizedClients;

	@Autowired
	ClientRegistrationRepository registrations;

	private final MockHttpSession session = new MockHttpSession();

	@BeforeEach
	void reset() {
		RecordingEnder.ENDED.clear();
		RecordingEnder.FAIL = false;
	}

	private AppOidcUser principal() {
		Instant now = Instant.parse("2026-12-13T12:00:00Z");
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-1", "preferred_username", "roger-test"));
		return new AppOidcUser(List.of(new SimpleGrantedAuthority("member:read")), token, null,
				new LinkedUser(7L, "roger-test", null));
	}

	private RequestPostProcessor login() {
		return oidcLogin().oidcUser(principal());
	}

	/** Guarda o client autorizado na sessão, como o callback do login faz. */
	private void storeClient(String refreshToken) {
		Instant now = Instant.parse("2026-12-13T12:00:00Z");
		OAuth2AccessToken access = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access", now,
				now.plusSeconds(300));
		OAuth2RefreshToken refresh = refreshToken == null ? null : new OAuth2RefreshToken(refreshToken, now);
		OAuth2AuthorizedClient client = new OAuth2AuthorizedClient(this.registrations.findByRegistrationId("keycloak"),
				"roger-test", access, refresh);
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setSession(this.session);
		this.authorizedClients.saveAuthorizedClient(client, new TestingAuthenticationToken("roger-test", "n"), request,
				new MockHttpServletResponse());
	}

	private String csrfToken() throws Exception {
		String body = this.mvc.perform(get("/api/me").session(this.session).with(login()))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(body, "$.csrfToken");
	}

	@Test
	void logoutEndsTheKeycloakSessionInvalidatesTheLocalOneAndClearsTheCookie() throws Exception {
		storeClient("refresh-1");
		String csrf = csrfToken();

		this.mvc.perform(post("/api/logout").session(this.session).with(login()).header("X-XSRF-TOKEN", csrf))
			.andExpect(status().isNoContent())
			.andExpect(header().doesNotExist("Location"))
			.andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.allOf(
					org.hamcrest.Matchers.startsWith("JSESSIONID=;"), org.hamcrest.Matchers.containsString("Max-Age=0"),
					org.hamcrest.Matchers.containsString("Path=/"), org.hamcrest.Matchers.containsString("HttpOnly"),
					org.hamcrest.Matchers.containsString("SameSite=Lax"))));

		assertThat(RecordingEnder.ENDED).containsExactly("refresh-1");
		assertThat(this.session.isInvalid()).isTrue();
	}

	@Test
	void keycloakFailureIsOnlyAWarningAndTheLocalLogoutGoesOn(CapturedOutput output) throws Exception {
		storeClient("refresh-secret-value");
		RecordingEnder.FAIL = true;
		String csrf = csrfToken();

		this.mvc.perform(post("/api/logout").session(this.session).with(login()).header("X-XSRF-TOKEN", csrf))
			.andExpect(status().isNoContent());

		assertThat(this.session.isInvalid()).isTrue();
		assertThat(output).contains("Não foi possível encerrar a sessão no Keycloak")
			.contains("IllegalStateException")
			.doesNotContain("refresh-secret-value")
			.doesNotContain("o corpo da resposta");
	}

	@Test
	void withoutARefreshTokenTheKeycloakIsNotCalledAndTheLogoutStillWorks(CapturedOutput output) throws Exception {
		storeClient(null);
		String csrf = csrfToken();

		this.mvc.perform(post("/api/logout").session(this.session).with(login()).header("X-XSRF-TOKEN", csrf))
			.andExpect(status().isNoContent());

		assertThat(RecordingEnder.ENDED).isEmpty();
		assertThat(this.session.isInvalid()).isTrue();
		assertThat(output).contains("Logout sem refresh token na sessão");
	}

	@Test
	void withoutAnyAuthorizedClientTheLogoutStillWorks() throws Exception {
		String csrf = csrfToken();

		this.mvc.perform(post("/api/logout").session(this.session).with(login()).header("X-XSRF-TOKEN", csrf))
			.andExpect(status().isNoContent());

		assertThat(RecordingEnder.ENDED).isEmpty();
		assertThat(this.session.isInvalid()).isTrue();
	}

	@Test
	void withoutTheCsrfHeaderTheLogoutIsRefusedAndNothingEnds() throws Exception {
		storeClient("refresh-1");

		this.mvc.perform(post("/api/logout").session(this.session).with(login()))
			.andExpect(status().isForbidden())
			.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.type")
				.value("urn:pfm:auth:csrf-invalido"));

		assertThat(RecordingEnder.ENDED).isEmpty();
		assertThat(this.session.isInvalid()).isFalse();
	}

	@Test
	void withoutASessionTheLogoutIsA401() throws Exception {
		this.mvc.perform(post("/api/logout"))
			.andExpect(status().isUnauthorized())
			.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.type")
				.value("urn:pfm:auth:nao-autenticado"));

		assertThat(RecordingEnder.ENDED).isEmpty();
	}

	@Test
	void logoutDoesNotAnswerGet() throws Exception {
		this.mvc.perform(get("/api/logout").session(this.session).with(login())).andExpect(status().isMethodNotAllowed());

		assertThat(RecordingEnder.ENDED).isEmpty();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class RecordingEnder {

		static final List<String> ENDED = new ArrayList<>();

		static volatile boolean FAIL;

		@Bean
		@Primary
		RemoteSessionEnder recordingSessionEnder() {
			return refreshToken -> {
				if (FAIL) {
					throw new IllegalStateException("o corpo da resposta com " + refreshToken);
				}
				ENDED.add(refreshToken);
			};
		}

	}

}
