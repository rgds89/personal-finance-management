package br.com.personal.finance.management.security.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

import jakarta.servlet.DispatcherType;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

/** Filter chain do BFF: /api/me, fluxo de login, falha de login e CORS (AD-1, AD-6, AD-10). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
class MeEndpointTest {

	@Autowired
	MockMvc mvc;

	private static AppOidcUser principal() {
		Instant now = Instant.now();
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-1", "preferred_username", "roger-test"));
		return new AppOidcUser(AuthorityUtils.NO_AUTHORITIES, token, null, new LinkedUser(7L, "roger-test", null));
	}

	@Test
	void meWithoutSessionIsA401ProblemJsonWithoutRedirect() throws Exception {
		mvc.perform(get("/api/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(header().doesNotExist("Location"))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.type").value("urn:pfm:auth:nao-autenticado"));
	}

	@Test
	void meWithSessionReturnsTheUserWithNullMember() throws Exception {
		mvc.perform(get("/api/me").with(oidcLogin().oidcUser(principal())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.appUserId").value(7))
			.andExpect(jsonPath("$.username").value("roger-test"))
			.andExpect(jsonPath("$.memberId").doesNotExist())
			.andExpect(jsonPath("$.memberName").doesNotExist())
			.andExpect(jsonPath("$.permissions").doesNotExist())
			.andExpect(jsonPath("$.csrfToken").doesNotExist());
	}

	@Test
	void apiRoutesWithoutSessionNeverRedirect() throws Exception {
		mvc.perform(get("/api/qualquer-coisa")).andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("Location"));
	}

	@Test
	void errorDispatchIsNotBlockedByTheDenyAllRule() throws Exception {
		// O MockMvc não refaz o despacho para /error como o container; simulamos o despacho ERROR na própria requisição.
		// Sem o permitAll de DispatcherType.ERROR, o /error cai no denyAll e o cliente vê 403 no lugar do status real.
		mvc.perform(get("/error").with(request -> {
			request.setDispatcherType(DispatcherType.ERROR);
			return request;
		})).andExpect(status().isInternalServerError());
	}

	@Test
	void authorizationRequestUsesPublicUrlPromptLoginAndPkce() throws Exception {
		MvcResult result = mvc.perform(get("/oauth2/authorization/keycloak")).andExpect(status().isFound()).andReturn();

		URI location = URI.create(result.getResponse().getHeader("Location"));
		var params = UriComponentsBuilder.fromUri(location).build().getQueryParams();
		assertThat(location.getScheme() + "://" + location.getAuthority() + location.getPath())
			.isEqualTo("http://localhost:8180/realms/finance/protocol/openid-connect/auth");
		assertThat(params.getFirst("prompt")).isEqualTo("login");
		assertThat(params.getFirst("code_challenge_method")).isEqualTo("S256");
		assertThat(params.getFirst("code_challenge")).isNotBlank();
		assertThat(params.getFirst("response_type")).isEqualTo("code");
		assertThat(params.getFirst("client_id")).isEqualTo("finance-bff");
		assertThat(params.getFirst("redirect_uri")).contains("localhost:8383/login/oauth2/code/keycloak");
	}

	@Test
	void failedCallbackGoesBackToTheFrontWithTheReasonAndNoSession() throws Exception {
		MockHttpSession session = new MockHttpSession();

		MvcResult result = mvc.perform(get("/login/oauth2/code/keycloak").param("error", "access_denied").session(session))
			.andExpect(status().isFound())
			.andReturn();

		assertThat(result.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000?login-erro=falha-login");
		mvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());
	}

	@Test
	void corsAllowsOnlyTheFrontOriginWithCredentials() throws Exception {
		mvc.perform(options("/api/me").header("Origin", "http://localhost:3000")
				.header("Access-Control-Request-Method", "GET"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
			.andExpect(header().string("Access-Control-Allow-Credentials", "true"));

		mvc.perform(get("/api/me").header("Origin", "http://localhost:3000").with(oidcLogin().oidcUser(principal())))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
	}

	@Test
	void corsPreflightAllowsTheWriteMethodsAndTheCsrfHeaderOfTheFront() throws Exception {
		for (String method : new String[] { "POST", "PUT", "PATCH", "DELETE" }) {
			mvc.perform(options("/api/me").header("Origin", "http://localhost:3000")
					.header("Access-Control-Request-Method", method)
					.header("Access-Control-Request-Headers", "X-XSRF-TOKEN, Content-Type"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
				.andExpect(header().string("Access-Control-Allow-Credentials", "true"))
				.andExpect(header().string("Access-Control-Allow-Methods", org.hamcrest.Matchers.containsString(method)))
				.andExpect(header().string("Access-Control-Allow-Headers",
						org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.containsStringIgnoringCase("X-XSRF-TOKEN"),
								org.hamcrest.Matchers.containsStringIgnoringCase("Content-Type"))));
		}
	}

	@Test
	void corsPreflightRefusesMethodsAndHeadersOutsideTheList() throws Exception {
		mvc.perform(options("/api/me").header("Origin", "http://localhost:3000")
				.header("Access-Control-Request-Method", "DELETE")
				.header("Access-Control-Request-Headers", "X-Outro-Header"))
			.andExpect(status().isForbidden());
		mvc.perform(options("/api/me").header("Origin", "http://localhost:3000")
				.header("Access-Control-Request-Method", "TRACE"))
			.andExpect(status().isForbidden());
	}

	@Test
	void corsRefusesOtherOriginsEvenOnLocalhostAndWithoutPreflight() throws Exception {
		mvc.perform(options("/api/me").header("Origin", "http://localhost:3001")
				.header("Access-Control-Request-Method", "GET"))
			.andExpect(status().isForbidden());
		mvc.perform(get("/api/me").header("Origin", "http://127.0.0.1:3000").with(oidcLogin().oidcUser(principal())))
			.andExpect(status().isForbidden());
	}

	@Test
	void apiDocsNeedASessionAndSwaggerEntryPointIsOpenWithOne() throws Exception {
		mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
		mvc.perform(get("/v3/api-docs").with(oidcLogin().oidcUser(principal()))).andExpect(status().isOk());
		mvc.perform(get("/swagger-ui.html").with(oidcLogin().oidcUser(principal())))
			.andExpect(status().is3xxRedirection());
	}

	@Test
	void healthIsOpenAndAnythingElseIsDenied() throws Exception {
		mvc.perform(get("/actuator/health")).andExpect(status().isOk());
		mvc.perform(get("/nao-existe").with(oidcLogin().oidcUser(principal()))).andExpect(status().isForbidden());
	}

}
