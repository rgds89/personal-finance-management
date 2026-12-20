package br.com.personal.finance.management.household.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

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

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.security.api.Permission;
import br.com.personal.finance.management.security.application.IdentityLinkService;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;
import br.com.personal.finance.management.security.identity.LoginRejectedException;

/**
 * {@code /api/members} e o pré-cadastro do AD-4, contra o MySQL. Sem {@code @Transactional}: cada pedido abre e fecha a
 * própria transação, e é o que ficou no banco que mostra se uma recusa desfez tudo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
class MemberApiTest {

	private static final String ISSUER = "http://localhost:8180/realms/finance";

	private static final String BOOTSTRAP = "roger-test";

	@Autowired
	MockMvc mvc;

	@Autowired
	IdentityLinkService identity;

	@Autowired
	JdbcTemplate jdbc;

	/** O titular, já vinculado pelo bootstrap e ainda sem membro. */
	private LinkedUser titular;

	@BeforeEach
	void firstLogin() {
		clean();
		this.titular = this.identity.link(ISSUER, "sub-titular", BOOTSTRAP, BOOTSTRAP);
	}

	@AfterEach
	void clean() {
		this.jdbc.update("UPDATE household_member SET created_by_user_id = NULL, updated_by_user_id = NULL");
		this.jdbc.update("UPDATE app_user SET member_id = NULL, created_by_user_id = NULL, updated_by_user_id = NULL");
		this.jdbc.update("DELETE FROM user_login");
		this.jdbc.update("DELETE FROM app_user");
		this.jdbc.update("DELETE FROM household_member");
	}

	@Test
	void createReturns201WithTheMemberActiveAndAtTheEndOfTheList() throws Exception {
		send(post("/api/members"), """
				{"name": "  Casa  ", "type": "HOUSEHOLD", "sortOrder": 5}""").andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Casa"))
			.andExpect(jsonPath("$.type").value("HOUSEHOLD"))
			.andExpect(jsonPath("$.sortOrder").value(5))
			.andExpect(jsonPath("$.active").value(true))
			.andExpect(jsonPath("$.login").doesNotExist());

		send(post("/api/members"), """
				{"name": "Roger", "type": "PERSON"}""").andExpect(status().isCreated())
			.andExpect(jsonPath("$.sortOrder").value(6));

		assertThat(this.jdbc.queryForList("SELECT created_by_user_id FROM household_member", Long.class))
			.containsOnly(this.titular.appUserId());
	}

	@Test
	void theListFollowsSortOrderAndThenName() throws Exception {
		create("Zeca", "PERSON", 1, null);
		create("Bia", "PERSON", 2, null);
		create("Ana", "PERSON", 2, null);

		this.mvc.perform(get("/api/members").with(asTitular()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].name", contains("Zeca", "Ana", "Bia")));
	}

	@Test
	void anInvalidNameIsA400WithTheFieldAndARepeatedOneIsA409() throws Exception {
		for (String name : List.of("", "   ", "n".repeat(61))) {
			send(post("/api/members"), """
					{"name": "%s", "type": "PERSON"}""".formatted(name)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.type").value("urn:pfm:validacao"))
				.andExpect(jsonPath("$.detail").value("Confira os campos e tente de novo."))
				.andExpect(jsonPath("$.errors[*].field", contains("name")));
		}
		send(post("/api/members"), """
				{"name": "Ana", "login": "com espaco"}""").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'type')].message").value("Informe o tipo."))
			.andExpect(jsonPath("$.errors[?(@.field == 'login')].message").value("O login não pode ter espaços."));
		assertThat(count("household_member")).isZero();

		long ana = create("Ana", "PERSON", null, null);
		long bia = create("Bia", "PERSON", null, null);
		assertRejected(send(post("/api/members"), """
				{"name": "ana", "type": "PERSON"}"""), 409, "nome-repetido");
		assertRejected(send(patch("/api/members/" + bia), """
				{"name": "Ana"}"""), 409, "nome-repetido");
		// O próprio nome não é repetição.
		send(patch("/api/members/" + ana), """
				{"name": "ANA"}""").andExpect(status().isOk());
		send(patch("/api/members/" + ana), """
				{"name": "  "}""").andExpect(status().isBadRequest());
		assertThat(count("household_member")).isEqualTo(2);
	}

	@Test
	void theSameLimitsHoldOnCreateAndOnPatch() throws Exception {
		long ana = create("Ana", "PERSON", 1, null);
		for (Map.Entry<String, String> invalid : List.of(Map.entry("sortOrder", "-1"),
				Map.entry("login", "\"" + "a".repeat(256) + "\""), Map.entry("login", "\"com espaco\""),
				Map.entry("login", "\"com\\u00a0espaco\""))) {
			String field = "\"%s\": %s".formatted(invalid.getKey(), invalid.getValue());
			for (ResultActions result : List.of(
					send(post("/api/members"), "{\"name\": \"Bia\", \"type\": \"PERSON\", " + field + "}"),
					send(patch("/api/members/" + ana), "{" + field + "}"))) {
				result.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.type").value("urn:pfm:validacao"))
					.andExpect(jsonPath("$.errors[*].field", contains(invalid.getKey())));
			}
		}
		send(patch("/api/members/" + ana), """
				{"name": "%s"}""".formatted("n".repeat(61))).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[*].field", contains("name")));

		assertThat(names()).containsExactly("Ana");
		assertThat(count("app_user")).isEqualTo(1);
	}

	@Test
	void theListShowsTheLoginOnlyOfWhoHasAccess() throws Exception {
		create("Ana", "PERSON", 1, "ana");
		create("Bia", "PERSON", 2, null);
		long caio = create("Caio", "PERSON", 3, "caio");
		// Quem já entrou segue ligado ao membro depois de perder o acesso, e mesmo assim não aparece.
		this.identity.link(ISSUER, "sub-caio", "caio", BOOTSTRAP);
		send(patch("/api/members/" + caio), """
				{"login": ""}""").andExpect(status().isOk());

		this.mvc.perform(get("/api/members").with(asTitular()))
			.andExpect(jsonPath("$[*].name", contains("Ana", "Bia", "Caio")))
			.andExpect(jsonPath("$[0].login").value("ana"))
			.andExpect(jsonPath("$[1].login").doesNotExist())
			.andExpect(jsonPath("$[2].login").doesNotExist());
	}

	@Test
	void aPatchRecordsWhoChangedTheMemberAndTheLogin() throws Exception {
		long id = create("Ana", "PERSON", null, "anna");
		this.jdbc.update("UPDATE household_member SET updated_by_user_id = NULL");
		this.jdbc.update("UPDATE app_user SET updated_by_user_id = NULL");

		send(patch("/api/members/" + id), """
				{"name": "Ana Maria", "login": "ana"}""").andExpect(status().isOk());

		assertThat(this.jdbc.queryForObject("SELECT updated_by_user_id FROM household_member", Long.class))
			.isEqualTo(this.titular.appUserId());
		assertThat(this.jdbc.queryForObject("SELECT updated_by_user_id FROM app_user WHERE username = 'ana'", Long.class))
			.isEqualTo(this.titular.appUserId());
	}

	@Test
	void aNewLoginCreatesAnActiveAppUserLinkedToTheMember() throws Exception {
		long id = create("Thaisa", "PERSON", null, "Thaisa-Test");

		assertThat(appUser("thaisa-test")).isEqualTo(new Access(id, true));
		this.mvc.perform(get("/api/members/" + id).with(asTitular()))
			.andExpect(jsonPath("$.login").value("thaisa-test"));
		assertThat(this.jdbc.queryForObject("SELECT created_by_user_id FROM app_user WHERE username = 'thaisa-test'",
				Long.class))
			.isEqualTo(this.titular.appUserId());
	}

	@Test
	void theBootstrapAppUserIsLinkedToTheMemberAndTheSessionSeesTheNameAtOnce() throws Exception {
		long id = create("Roger", "PERSON", null, "Roger-Test");

		assertThat(count("app_user")).isEqualTo(1);
		assertThat(appUser(BOOTSTRAP)).isEqualTo(new Access(id, true));
		// A sessão nasceu sem membro; o /api/me lê o valor atual.
		this.mvc.perform(get("/api/me").with(asTitular()))
			.andExpect(jsonPath("$.memberId").value(id))
			.andExpect(jsonPath("$.memberName").value("Roger"));
	}

	@Test
	void theLoginOfAnotherMemberIsRefusedAndNothingIsSaved() throws Exception {
		long ana = create("Ana", "PERSON", null, "ana");
		long bia = create("Bia", "PERSON", null, null);

		assertRejected(send(post("/api/members"), """
				{"name": "Caio", "type": "PERSON", "login": "ana"}"""), 422, "login-de-outro-membro");
		assertRejected(send(patch("/api/members/" + bia), """
				{"name": "Beatriz", "login": "ANA"}"""), 422, "login-de-outro-membro");

		assertThat(names()).containsExactlyInAnyOrder("Ana", "Bia");
		assertThat(appUser("ana")).isEqualTo(new Access(ana, true));
	}

	@Test
	void onlyAPersonHasALogin() throws Exception {
		assertRejected(send(post("/api/members"), """
				{"name": "Casa", "type": "HOUSEHOLD", "login": "casa"}"""), 422, "login-em-membro-casa");
		assertThat(count("household_member")).isZero();
		assertThat(count("app_user")).isEqualTo(1);

		long casa = create("Casa", "HOUSEHOLD", null, null);
		assertRejected(send(patch("/api/members/" + casa), """
				{"login": "casa"}"""), 422, "login-em-membro-casa");
		long ana = create("Ana", "PERSON", null, "ana");
		assertRejected(send(patch("/api/members/" + ana), """
				{"type": "HOUSEHOLD"}"""), 422, "login-em-membro-casa");
		assertThat(type(ana)).isEqualTo("PERSON");

		// Retirando o login no mesmo pedido, o tipo muda.
		send(patch("/api/members/" + ana), """
				{"type": "HOUSEHOLD", "login": ""}""").andExpect(status().isOk());
		assertThat(type(ana)).isEqualTo("HOUSEHOLD");
	}

	@Test
	void aLoginThatNeverEnteredIsRenamed() throws Exception {
		long id = create("Ana", "PERSON", null, "anna");

		send(patch("/api/members/" + id), """
				{"login": "ana"}""").andExpect(status().isOk()).andExpect(jsonPath("$.login").value("ana"));

		assertThat(usernames()).containsExactlyInAnyOrder(BOOTSTRAP, "ana");
		assertThat(appUser("ana")).isEqualTo(new Access(id, true));
	}

	@Test
	void anAccentOnlyChangeIsStillARename() throws Exception {
		create("José", "PERSON", null, "jose");
		long id = this.jdbc.queryForObject("SELECT id FROM household_member", Long.class);

		send(patch("/api/members/" + id), """
				{"login": "josé"}""").andExpect(status().isOk()).andExpect(jsonPath("$.login").value("josé"));

		assertThat(count("app_user")).isEqualTo(2);
	}

	@Test
	void changingToAnAppUserWithoutMemberLinksItAndReleasesTheOldOne() throws Exception {
		long id = create("Roger", "PERSON", null, "rogr");

		send(patch("/api/members/" + id), """
				{"login": "%s"}""".formatted(BOOTSTRAP)).andExpect(status().isOk());

		assertThat(appUser(BOOTSTRAP)).isEqualTo(new Access(id, true));
		assertThat(appUser("rogr")).isEqualTo(new Access(null, false));
	}

	@Test
	void theLoginOfWhoAlreadyEnteredDoesNotChange() throws Exception {
		long id = create("Ana", "PERSON", null, "ana");
		this.identity.link(ISSUER, "sub-ana", "ana", BOOTSTRAP);

		assertRejected(send(patch("/api/members/" + id), """
				{"name": "Ana Maria", "login": "ana.maria"}"""), 422, "login-nao-pode-mudar");

		assertThat(names()).containsExactly("Ana");
		assertThat(usernames()).containsExactlyInAnyOrder(BOOTSTRAP, "ana");
		assertThat(appUser("ana")).isEqualTo(new Access(id, true));
	}

	@Test
	void removingTheLoginBlocksTheNextLogin() throws Exception {
		long id = create("Ana", "PERSON", null, "ana");
		this.identity.link(ISSUER, "sub-ana", "ana", BOOTSTRAP);

		send(patch("/api/members/" + id), """
				{"login": ""}""").andExpect(status().isOk()).andExpect(jsonPath("$.login").doesNotExist());

		assertThat(appUser("ana")).isEqualTo(new Access(id, false));
		assertThatThrownBy(() -> this.identity.link(ISSUER, "sub-ana", "ana", BOOTSTRAP))
			.isInstanceOfSatisfying(LoginRejectedException.class,
					e -> assertThat(e.reason()).isEqualTo(LoginRejectedException.USER_INACTIVE));
	}

	@Test
	void removingALoginThatNeverEnteredAlsoReleasesTheMember() throws Exception {
		long id = create("Ana", "PERSON", null, "anna");

		send(patch("/api/members/" + id), """
				{"login": ""}""").andExpect(status().isOk());

		assertThat(appUser("anna")).isEqualTo(new Access(null, false));
		assertThatThrownBy(() -> this.identity.link(ISSUER, "sub-ana", "anna", BOOTSTRAP))
			.isInstanceOfSatisfying(LoginRejectedException.class,
					e -> assertThat(e.reason()).isEqualTo(LoginRejectedException.USER_INACTIVE));
		// Outro username pode ser informado, e o solto volta a ficar ativo quando for ligado.
		send(patch("/api/members/" + id), """
				{"login": "ana"}""").andExpect(status().isOk());
		long outra = create("Anna", "PERSON", null, "anna");
		assertThat(appUser("ana")).isEqualTo(new Access(id, true));
		assertThat(appUser("anna")).isEqualTo(new Access(outra, true));
	}

	@Test
	void theSameLoginIsReactivatedAndAnotherOneIsRefused() throws Exception {
		long id = create("Ana", "PERSON", null, "ana");
		this.identity.link(ISSUER, "sub-ana", "ana", BOOTSTRAP);
		send(patch("/api/members/" + id), """
				{"login": ""}""").andExpect(status().isOk());

		assertRejected(send(patch("/api/members/" + id), """
				{"login": "outra"}"""), 422, "login-nao-pode-mudar").andExpect(jsonPath("$.detail")
			.value("Este membro já entrou no app com o login “ana”, e só esse login pode ser usado por ele."));
		assertThat(appUser("ana")).isEqualTo(new Access(id, false));
		assertThat(usernames()).containsExactlyInAnyOrder(BOOTSTRAP, "ana");

		send(patch("/api/members/" + id), """
				{"login": "Ana"}""").andExpect(status().isOk()).andExpect(jsonPath("$.login").value("ana"));
		assertThat(appUser("ana")).isEqualTo(new Access(id, true));
		assertThat(this.identity.link(ISSUER, "sub-ana", "ana", BOOTSTRAP).memberId()).isEqualTo(id);
	}

	@Test
	void nobodyRemovesTheirOwnLogin() throws Exception {
		long id = create("Roger", "PERSON", null, BOOTSTRAP);

		assertRejected(send(patch("/api/members/" + id), """
				{"name": "Outro", "login": ""}"""), 422, "proprio-login");

		assertThat(names()).containsExactly("Roger");
		assertThat(appUser(BOOTSTRAP)).isEqualTo(new Access(id, true));
	}

	@Test
	void aDeactivatedMemberLeavesTheSelectorsButKeepsItsRecordAndLogin() throws Exception {
		long ana = create("Ana", "PERSON", null, "ana");
		create("Bia", "PERSON", null, null);

		send(patch("/api/members/" + ana), """
				{"active": false}""").andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));

		this.mvc.perform(get("/api/members").param("active", "true").with(asTitular()))
			.andExpect(jsonPath("$[*].name", contains("Bia")));
		this.mvc.perform(get("/api/members").with(asTitular()))
			.andExpect(jsonPath("$[*].name", contains("Ana", "Bia")));
		this.mvc.perform(get("/api/members/" + ana).with(asTitular()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(false))
			.andExpect(jsonPath("$.login").value("ana"));
		assertThat(appUser("ana")).isEqualTo(new Access(ana, true));

		assertRejected(this.mvc.perform(get("/api/members/999999").with(asTitular())), 404, "membro-nao-encontrado");
		assertRejected(send(patch("/api/members/999999"), """
				{"active": false}"""), 404, "membro-nao-encontrado");
	}

	@Test
	void theFamiliarReadsButDoesNotWrite() throws Exception {
		long ana = create("Ana", "PERSON", null, null);

		this.mvc.perform(get("/api/members").with(asFamiliar())).andExpect(status().isOk());
		this.mvc.perform(get("/api/members/" + ana).with(asFamiliar())).andExpect(status().isOk());
		for (MockHttpServletRequestBuilder write : List.of(post("/api/members"), patch("/api/members/" + ana))) {
			this.mvc
				.perform(write.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"name": "Bia", "type": "PERSON", "login": "bia"}""")
					.with(asFamiliar())
					.with(csrf().asHeader()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.type").value("urn:pfm:auth:sem-permissao"));
		}

		assertThat(names()).containsExactly("Ana");
		assertThat(count("app_user")).isEqualTo(1);
	}

	@Test
	void theRegisteredPersonEntersAndTheAppKnowsWhoTheyAre() throws Exception {
		long id = create("Thaisa", "PERSON", null, "thaisa-test");

		LinkedUser linked = this.identity.link(ISSUER, "sub-thaisa", "Thaisa-Test", BOOTSTRAP);

		assertThat(linked.memberId()).isEqualTo(id);
		this.mvc.perform(get("/api/me").with(as(linked, familiar())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.memberId").value(id))
			.andExpect(jsonPath("$.memberName").value("Thaisa"));
	}

	private record Access(Long memberId, boolean active) {
	}

	private Access appUser(String username) {
		return this.jdbc.queryForObject("SELECT member_id, active FROM app_user WHERE BINARY username = ?",
				(row, index) -> new Access(row.getObject("member_id", Long.class), row.getBoolean("active")),
				username);
	}

	private List<String> usernames() {
		return this.jdbc.queryForList("SELECT username FROM app_user", String.class);
	}

	private List<String> names() {
		return this.jdbc.queryForList("SELECT name FROM household_member", String.class);
	}

	private String type(long id) {
		return this.jdbc.queryForObject("SELECT type FROM household_member WHERE id = ?", String.class, id);
	}

	private int count(String table) {
		return this.jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
	}

	private long create(String name, String type, Integer sortOrder, String login) throws Exception {
		String body = send(post("/api/members"), """
				{"name": "%s", "type": "%s", "sortOrder": %s, "login": %s}""".formatted(name, type, sortOrder,
				login == null ? null : "\"" + login + "\""))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
		return this.mvc.perform(request.contentType(MediaType.APPLICATION_JSON)
			.characterEncoding(StandardCharsets.UTF_8)
			.content(json)
			.with(asTitular())
			.with(csrf().asHeader()));
	}

	private static ResultActions assertRejected(ResultActions result, int status, String reason) throws Exception {
		return result.andExpect(status().is(status))
			.andExpect(jsonPath("$.type").value("urn:pfm:household:" + reason))
			.andExpect(jsonPath("$.detail").isNotEmpty());
	}

	private RequestPostProcessor asTitular() {
		return as(this.titular, Arrays.asList(Permission.values()));
	}

	private RequestPostProcessor asFamiliar() {
		return as(this.titular, familiar());
	}

	/** As permissões do perfil {@code familiar} (AD-8 do sistema). */
	private static List<Permission> familiar() {
		return Arrays.stream(Permission.values())
			.filter(permission -> permission.value().endsWith(":read") || List
				.of(Permission.IMPORT_WRITE, Permission.CLASSIFICATION_WRITE, Permission.CASH_WRITE,
						Permission.PLANNING_WRITE, Permission.PAYROLL_WRITE)
				.contains(permission))
			.toList();
	}

	private static RequestPostProcessor as(LinkedUser user, List<Permission> permissions) {
		Instant now = Instant.now();
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-" + user.username(), "preferred_username", user.username()));
		return oidcLogin().oidcUser(new AppOidcUser(
				permissions.stream().map(permission -> new SimpleGrantedAuthority(permission.value())).toList(), token,
				null, user));
	}

}
