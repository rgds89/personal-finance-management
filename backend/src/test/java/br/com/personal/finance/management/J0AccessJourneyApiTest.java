package br.com.personal.finance.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import br.com.personal.finance.management.security.application.IdentityLinkService;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A J0 de acesso de ponta a ponta pela API, com as permissões que os perfis {@code titular} e {@code familiar} têm no
 * realm versionado: o titular cadastra a família e as contas sem nenhum 403; o familiar entra, lê, e recebe 403 em tudo
 * o que o titular gravou.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
class J0AccessJourneyApiTest {

	private static final String ISSUER = "http://localhost:8180/realms/finance";

	private static final String TITULAR = "roger-test";

	private static final String FAMILIAR = "thaisa-test";

	private static final List<String> DOMAIN_TABLES = List.of("app_user", "household_member", "account",
			"account_import_format", "card");

	@Autowired
	MockMvc mvc;

	@Autowired
	IdentityLinkService identity;

	@Autowired
	JdbcTemplate jdbc;

	/** Tudo o que o titular gravou, para o familiar tentar igual. */
	private final List<Supplier<MockHttpServletRequestBuilder>> titularWrites = new ArrayList<>();

	@BeforeEach
	@AfterEach
	void clean() {
		this.jdbc.update("DELETE FROM card");
		this.jdbc.update("DELETE FROM account_import_format");
		this.jdbc.update("UPDATE account SET payment_account_id = NULL");
		this.jdbc.update("DELETE FROM account");
		this.jdbc.update("UPDATE household_member SET created_by_user_id = NULL, updated_by_user_id = NULL");
		this.jdbc.update("UPDATE app_user SET member_id = NULL, created_by_user_id = NULL, updated_by_user_id = NULL");
		this.jdbc.update("DELETE FROM user_login");
		this.jdbc.update("DELETE FROM app_user");
		this.jdbc.update("DELETE FROM household_member");
	}

	@Test
	void theTitularRegistersTheFamilyAndTheFamiliarEntersWithoutWriting() throws Exception {
		RequestPostProcessor titular = firstLogin(TITULAR, "titular");

		// Passo 1 da J0: Início vazio, sem contas.
		this.mvc.perform(get("/api/me").with(titular)).andExpect(status().isOk());
		this.mvc.perform(get("/api/accounts").param("active", "true").with(titular))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", empty()));
		this.mvc.perform(get("/api/members").with(titular)).andExpect(status().isOk());

		// Passo 2: membros com os logins, conta corrente, dinheiro vivo e cartões.
		long roger = created(titular, "/api/members", """
				{"name": "Roger", "type": "PERSON", "login": "%s"}""".formatted(TITULAR));
		long thaisa = created(titular, "/api/members", """
				{"name": "Thaisa", "type": "PERSON", "login": "%s"}""".formatted(FAMILIAR));
		long checking = created(titular, "/api/accounts", """
				{"name": "Itaú Corrente", "type": "CHECKING", "institution": "Itaú", "holderMemberId": %d,
				 "externalRef": "1234/56789-0", "importFormats": ["ITAU_CHECKING_PDF", "ITAU_CHECKING_OFX"]}"""
			.formatted(roger));
		created(titular, "/api/accounts", """
				{"name": "Carteira", "type": "CASH"}""");
		long itauCard = created(titular, "/api/accounts", """
				{"name": "Cartão Itaú", "type": "CREDIT_CARD", "closingDay": 1, "dueDay": 10,
				 "paymentAccountId": %d, "importFormats": ["ITAU_CARD_PDF"],
				 "cards": [{"lastDigits": "1234", "memberId": %d}]}""".formatted(checking, roger));
		created(titular, "/api/accounts", """
				{"name": "Cartão C6", "type": "CREDIT_CARD", "closingDay": 5, "dueDay": 15,
				 "paymentAccountId": %d, "importFormats": ["C6_CARD_PDF"],
				 "cards": [{"lastDigits": "5678", "memberId": %d}]}""".formatted(checking, thaisa));
		updated(titular, "/api/members/" + thaisa, """
				{"sortOrder": 2}""");
		updated(titular, "/api/accounts/" + itauCard, """
				{"version": 0, "creditLimit": "5000.00"}""");

		// Passo 3: de volta ao Início, há conta ativa.
		this.mvc.perform(get("/api/accounts").param("active", "true").with(titular))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].name",
					containsInAnyOrder("Itaú Corrente", "Carteira", "Cartão Itaú", "Cartão C6")));

		RequestPostProcessor familiar = firstLogin(FAMILIAR, "familiar");

		this.mvc.perform(get("/api/me").with(familiar))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.memberName").value("Thaisa"));
		for (String path : List.of("/api/accounts", "/api/accounts?active=true", "/api/accounts/" + checking,
				"/api/members", "/api/members/" + thaisa)) {
			this.mvc.perform(get(path).with(familiar)).andExpect(status().isOk());
		}

		Map<String, List<Map<String, Object>>> before = snapshot();
		assertThat(this.titularWrites).hasSize(8);
		for (Supplier<MockHttpServletRequestBuilder> write : this.titularWrites) {
			this.mvc.perform(write.get().with(familiar).with(csrf().asHeader()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.type").value("urn:pfm:auth:sem-permissao"));
		}
		assertThat(snapshot()).isEqualTo(before);
	}

	/** O primeiro login liga o usuário do Keycloak ao cadastro; a sessão leva as permissões do perfil. */
	private RequestPostProcessor firstLogin(String username, String profile) {
		LinkedUser user = this.identity.link(ISSUER, "sub-" + username, username, TITULAR);
		Instant now = Instant.parse("2026-12-13T12:00:00Z");
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-" + username, "preferred_username", username));
		AppOidcUser principal = new AppOidcUser(permissionsOf(profile), token, null, user);
		return oidcLogin().oidcUser(principal);
	}

	private static List<SimpleGrantedAuthority> permissionsOf(String profile) {
		Path file = Path.of("../docker/keycloak/realm-finance.json");
		if (!Files.exists(file)) {
			file = Path.of("docker/keycloak/realm-finance.json");
		}
		JsonNode realm;
		try {
			realm = JsonMapper.builder().build().readTree(Files.readString(file));
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
		List<SimpleGrantedAuthority> permissions = new ArrayList<>();
		for (JsonNode role : realm.path("roles").path("client").path("finance-bff")) {
			if (profile.equals(role.path("name").asString())) {
				role.path("composites")
					.path("client")
					.path("finance-bff")
					.forEach(name -> permissions.add(new SimpleGrantedAuthority(name.asString())));
			}
		}
		assertThat(permissions).as("permissões do perfil %s no realm", profile).isNotEmpty();
		return permissions;
	}

	private long created(RequestPostProcessor user, String path, String body) throws Exception {
		this.titularWrites.add(() -> json(post(path), body));
		byte[] response = send(user, json(post(path), body)).andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsByteArray();
		Number id = JsonPath.read(new String(response, StandardCharsets.UTF_8), "$.id");
		return id.longValue();
	}

	private void updated(RequestPostProcessor user, String path, String body) throws Exception {
		this.titularWrites.add(() -> json(patch(path), body));
		send(user, json(patch(path), body)).andExpect(status().isOk());
	}

	private ResultActions send(RequestPostProcessor user, MockHttpServletRequestBuilder request) throws Exception {
		return this.mvc.perform(request.with(user).with(csrf().asHeader()));
	}

	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private Map<String, List<Map<String, Object>>> snapshot() {
		return DOMAIN_TABLES.stream()
			.collect(Collectors.toMap(table -> table,
					table -> this.jdbc.queryForList("SELECT * FROM " + table)));
	}

}
