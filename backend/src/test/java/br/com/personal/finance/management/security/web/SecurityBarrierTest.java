package br.com.personal.finance.management.security.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.security.api.Permission;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

/**
 * A barreira do BFF pela filter chain (AD-6, AD-8, AD-9, AD-10, AD-13, AD-15), com um controller de teste que
 * tem rotas de escrita. O token CSRF é o real, lido do {@code /api/me} na mesma sessão.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, SecurityBarrierTest.Probe.class })
class SecurityBarrierTest {

	private static final String NOT_AUTHENTICATED = "urn:pfm:auth:nao-autenticado";

	private static final String FORBIDDEN = "urn:pfm:auth:sem-permissao";

	private static final String INVALID_CSRF = "urn:pfm:auth:csrf-invalido";

	private static final List<HttpMethod> WRITES = List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH,
			HttpMethod.DELETE);

	@Autowired
	MockMvc mvc;

	private final MockHttpSession session = new MockHttpSession();

	@BeforeEach
	void resetProbe() {
		Probe.EXECUTED.set(0);
	}

	private static RequestPostProcessor login(String... permissions) {
		Instant now = Instant.parse("2026-12-13T12:00:00Z");
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-1", "preferred_username", "roger-test"));
		List<SimpleGrantedAuthority> authorities = Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList();
		AppOidcUser principal = new AppOidcUser(authorities, token, null, new LinkedUser(7L, "roger-test", null));
		return oidcLogin().oidcUser(principal);
	}

	private String csrfToken() throws Exception {
		String body = this.mvc.perform(get("/api/me").session(this.session).with(login()))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(body, "$.csrfToken");
	}

	/** Título e texto de cada erro (AD-15), escritos aqui por extenso para o teste não copiar o código. */
	private static final Map<String, List<String>> TEXTS = Map.of(
			NOT_AUTHENTICATED, List.of("Não autenticado", "Entre para continuar."),
			FORBIDDEN, List.of("Sem permissão", "Você não tem acesso a esta área."),
			INVALID_CSRF, List.of("Requisição não confirmada", "Não foi possível confirmar o pedido. Tente de novo."));

	private static void assertProblem(ResultActions result, int status, String type) throws Exception {
		result.andExpect(status().is(status))
			.andExpect(header().doesNotExist("Location"))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

		// Lido dos bytes como UTF-8, para um acento mal codificado aparecer.
		String body = new String(result.andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
		Map<String, Object> problem = JsonPath.read(body, "$");
		assertThat(problem).containsEntry("type", type)
			.containsEntry("status", status)
			.containsEntry("title", TEXTS.get(type).get(0))
			.containsEntry("detail", TEXTS.get(type).get(1));
	}

	@Test
	void withoutSessionEveryApiMethodIsA401EvenWithoutCsrfToken() throws Exception {
		for (HttpMethod method : List.of(HttpMethod.GET, HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH,
				HttpMethod.DELETE)) {
			assertProblem(this.mvc.perform(request(method, "/api/probe")), 401, NOT_AUTHENTICATED);
		}
		assertThat(Probe.EXECUTED).hasValue(0);
	}

	@Test
	void withoutSessionNothingOutsideTheLoginFlowRedirectsABrowser() throws Exception {
		for (String path : List.of("/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs", "/login", "/logout",
				"/nao-existe")) {
			assertProblem(this.mvc.perform(get(path).accept(MediaType.TEXT_HTML)), 401, NOT_AUTHENTICATED);
		}
	}

	@Test
	void writeWithoutTheHeaderTokenIsA403CsrfAndNothingRuns() throws Exception {
		String token = csrfToken();
		for (HttpMethod method : WRITES) {
			assertProblem(this.mvc.perform(request(method, "/api/probe").session(this.session)
				.with(login("account:write"))), 403, INVALID_CSRF);
		}
		assertProblem(this.mvc.perform(post("/api/probe").session(this.session)
			.with(login("account:write"))
			.header("X-XSRF-TOKEN", "outro-valor")), 403, INVALID_CSRF);
		assertProblem(this.mvc.perform(post("/api/probe").session(this.session)
			.with(login("account:write"))
			.param("_csrf", token)), 403, INVALID_CSRF);
		assertThat(Probe.EXECUTED).hasValue(0);
	}

	@Test
	void theTokenOfMeIsAcceptedOnTheNextWrites() throws Exception {
		String token = csrfToken();
		for (HttpMethod method : WRITES) {
			this.mvc.perform(request(method, "/api/probe").session(this.session)
				.with(login("account:write"))
				.header("X-XSRF-TOKEN", token)).andExpect(status().isOk());
		}
		assertThat(Probe.EXECUTED).hasValue(WRITES.size());
	}

	@Test
	void methodWithoutTheAuthorityIsA403WithoutSayingWhichOne() throws Exception {
		String token = csrfToken();
		assertProblem(this.mvc.perform(get("/api/probe").with(login())), 403, FORBIDDEN);
		for (HttpMethod method : WRITES) {
			ResultActions result = this.mvc.perform(request(method, "/api/probe").session(this.session)
				.with(login("account:read"))
				.header("X-XSRF-TOKEN", token));
			assertProblem(result, 403, FORBIDDEN);
			assertThat(result.andReturn().getResponse().getContentAsString()).doesNotContain("account");
		}
		assertThat(Probe.EXECUTED).hasValue(0);
		this.mvc.perform(get("/api/probe").with(login("account:read"))).andExpect(status().isOk());
	}

	@Test
	void anAuthenticationExceptionInsideMvcIsA401NotA500() throws Exception {
		assertProblem(this.mvc.perform(get("/api/probe/sem-credencial").with(login())), 401, NOT_AUTHENTICATED);
	}

	@Test
	void multipartFromAnotherOriginIsRefusedEvenWithSessionAndToken() throws Exception {
		String token = csrfToken();
		MockMultipartFile file = new MockMultipartFile("file", "extrato.ofx", "text/plain", "x".getBytes());

		for (String origin : List.of("http://localhost:3001", "http://127.0.0.1:3000")) {
			this.mvc.perform(multipart("/api/probe/upload").file(file)
				.session(this.session)
				.with(login("account:write"))
				.header("X-XSRF-TOKEN", token)
				.header("Origin", origin)).andExpect(status().isForbidden());
		}
		assertThat(Probe.EXECUTED).hasValue(0);

		this.mvc.perform(multipart("/api/probe/upload").file(file)
			.session(this.session)
			.with(login("account:write"))
			.header("X-XSRF-TOKEN", token)
			.header("Origin", "http://localhost:3000")).andExpect(status().isOk());
		assertThat(Probe.EXECUTED).hasValue(1);
	}

	@Test
	void meListsThePermissionsInCatalogueOrderWithTheSecurityHeaders() throws Exception {
		List<String> catalogue = Arrays.stream(Permission.values()).map(Permission::value).toList();
		List<String> granted = new ArrayList<>(catalogue.reversed());
		granted.add("SCOPE_openid");

		this.mvc.perform(get("/api/me").with(login(granted.toArray(String[]::new))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.permissions", contains(catalogue.toArray())))
			.andExpect(jsonPath("$.csrfToken").isNotEmpty())
			.andExpect(header().string("X-Content-Type-Options", "nosniff"))
			.andExpect(header().string("X-Frame-Options", "DENY"))
			.andExpect(header().string("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate"));
	}

	@Test
	void theOpenApiDoesNotAskTheClientForTheCsrfTokenOfMe() throws Exception {
		this.mvc.perform(get("/v3/api-docs").with(login()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/api/me'].get").exists())
			.andExpect(jsonPath("$.paths['/api/me'].get.parameters").doesNotExist());
	}

	@Test
	void unknownPathsAndTheDefaultLogoutAreDeniedToASession() throws Exception {
		String token = csrfToken();
		assertProblem(this.mvc.perform(get("/nao-existe").with(login())), 403, FORBIDDEN);
		assertProblem(this.mvc.perform(post("/logout").session(this.session)
			.with(login())
			.header("X-XSRF-TOKEN", token)), 403, FORBIDDEN);
	}

	@RestController
	static class Probe {

		/** Estático: o controller é um proxy do method security, e o campo não se lê por ele. */
		static final AtomicInteger EXECUTED = new AtomicInteger();

		@GetMapping("/api/probe")
		@PreAuthorize("hasAuthority('account:read')")
		public String read() {
			return "ok";
		}

		@GetMapping("/api/probe/sem-credencial")
		@PreAuthorize("isAuthenticated()")
		public String withoutCredentials() {
			throw new AuthenticationCredentialsNotFoundException("sem credencial");
		}

		/** Package-private de propósito: o method security também precisa valer aqui. */
		@RequestMapping(path = "/api/probe",
				method = { RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH, RequestMethod.DELETE })
		@PreAuthorize("hasAuthority('account:write')")
		String write() {
			EXECUTED.incrementAndGet();
			return "ok";
		}

		@PostMapping("/api/probe/upload")
		@PreAuthorize("hasAuthority('account:write')")
		public String upload(@RequestPart("file") MultipartFile file) {
			EXECUTED.incrementAndGet();
			return "ok";
		}

	}

}
