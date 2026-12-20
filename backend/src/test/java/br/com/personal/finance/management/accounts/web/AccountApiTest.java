package br.com.personal.finance.management.accounts.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.accounts.api.AccountChange;
import br.com.personal.finance.management.accounts.api.AccountChangeGuardPort;
import br.com.personal.finance.management.accounts.api.ImportFormat;
import br.com.personal.finance.management.security.api.Permission;
import br.com.personal.finance.management.security.application.IdentityLinkService;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

/**
 * {@code /api/accounts} contra o MySQL. Sem {@code @Transactional}: cada pedido abre e fecha a própria transação, e é o
 * que ficou no banco que mostra se uma recusa desfez tudo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
class AccountApiTest {

	private static final String BOOTSTRAP = "roger-test";

	@Autowired
	MockMvc mvc;

	@Autowired
	IdentityLinkService identity;

	@Autowired
	JdbcTemplate jdbc;

	/** Faz as vezes do histórico que o E2 vai trazer. Sem combinar nada, não recusa. */
	@MockitoBean
	AccountChangeGuardPort guard;

	private LinkedUser titular;

	private long member;

	@BeforeEach
	void firstLogin() {
		clean();
		this.titular = this.identity.link("http://localhost:8180/realms/finance", "sub-titular", BOOTSTRAP, BOOTSTRAP);
		this.jdbc.update("INSERT INTO household_member (name, type, active, created_at, updated_at) "
				+ "VALUES ('Ana', 'PERSON', TRUE, NOW(6), NOW(6))");
		this.member = this.jdbc.queryForObject("SELECT id FROM household_member", Long.class);
	}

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
	void aCheckingAccountWithBothItauFormatsIsCreatedActiveAtVersionZero() throws Exception {
		send(post("/api/accounts"), """
				{"name": "  Itaú Corrente  ", "type": "CHECKING", "institution": "Itaú", "holderMemberId": %d,
				 "externalRef": "  1234/56789-0  ", "importFormats": ["ITAU_CHECKING_OFX", "ITAU_CHECKING_PDF"]}"""
			.formatted(this.member)).andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Itaú Corrente"))
			.andExpect(jsonPath("$.externalRef").value("1234/56789-0"))
			.andExpect(jsonPath("$.openingBalance").value("0.00"))
			.andExpect(jsonPath("$.openingBalanceDate").doesNotExist())
			.andExpect(jsonPath("$.active").value(true))
			.andExpect(jsonPath("$.version").value(0))
			.andExpect(jsonPath("$.holderMemberId").value(this.member))
			.andExpect(jsonPath("$.importFormats", contains("ITAU_CHECKING_PDF", "ITAU_CHECKING_OFX")));

		assertThat(this.jdbc.queryForList("SELECT file_type FROM account_import_format ORDER BY file_type",
				String.class))
			.containsExactly("OFX", "PDF");
		for (String table : List.of("account", "account_import_format")) {
			assertThat(this.jdbc.queryForList("SELECT created_by_user_id FROM " + table, Long.class))
				.containsOnly(this.titular.appUserId());
		}
	}

	@Test
	void cashAndInvestmentAccountsKeepTheirOwnFields() throws Exception {
		send(post("/api/accounts"), """
				{"name": "Carteira", "type": "CASH", "openingBalance": "-12.50", "openingBalanceDate": "2026-12-01"}""")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.openingBalance").value("-12.50"))
			.andExpect(jsonPath("$.openingBalanceDate").value("2026-12-01"))
			.andExpect(jsonPath("$.importFormats", empty()));
		send(post("/api/accounts"), """
				{"name": "Reserva", "type": "INVESTMENT", "emergencyReserve": true}""")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.emergencyReserve").value(true));
		assertRejected(send(post("/api/accounts"), """
				{"name": "Outra", "type": "CASH", "emergencyReserve": true}"""), 422, "reserva-so-em-aplicacao");
		assertThat(count("account")).isEqualTo(2);
	}

	@Test
	void aSecondPdfFormatOrAFormatOfAnotherTypeSavesNothing() throws Exception {
		assertRejected(send(post("/api/accounts"), """
				{"name": "Cartão", "type": "CREDIT_CARD", "importFormats": ["ITAU_CARD_PDF", "C6_CARD_PDF"]}"""), 422,
				"formato-repetido");
		assertRejected(send(post("/api/accounts"), """
				{"name": "Corrente", "type": "CHECKING", "importFormats": ["C6_CARD_PDF"]}"""), 422,
				"formato-de-outro-tipo");
		assertRejected(send(post("/api/accounts"), """
				{"name": "Carteira", "type": "CASH", "importFormats": ["ITAU_CHECKING_PDF"]}"""), 422,
				"formato-de-outro-tipo");
		assertThat(count("account")).isZero();

		long card = create("""
				{"name": "Cartão", "type": "CREDIT_CARD", "importFormats": ["ITAU_CARD_PDF"]}""");
		assertRejected(send(patch("/api/accounts/" + card), """
				{"version": 0, "importFormats": ["ITAU_CARD_PDF", "C6_CARD_PDF"]}"""), 422, "formato-repetido");
		assertThat(formats()).containsExactly("ITAU_CARD_PDF");
	}

	@Test
	void cardFieldsOutsideACreditCardAreRefusedByTheApiAndByTheDatabase() throws Exception {
		for (String field : List.of("\"closingDay\": 1", "\"dueDay\": 10", "\"creditLimit\": \"100.00\"",
				"\"paymentAccountId\": 1", "\"cards\": [{\"lastDigits\": \"1234\"}]")) {
			assertRejected(send(post("/api/accounts"),
					"{\"name\": \"Corrente\", \"type\": \"CHECKING\", " + field + "}"), 422, "campo-so-de-cartao");
		}
		assertThat(count("account")).isZero();

		long checking = create("""
				{"name": "Corrente", "type": "CHECKING"}""");
		assertRejected(send(patch("/api/accounts/" + checking), """
				{"version": 0, "name": "Outro", "closingDay": 5}"""), 422, "campo-so-de-cartao");
		assertThat(names()).containsExactly("Corrente");
		assertThatThrownBy(() -> this.jdbc.update("UPDATE account SET closing_day = 5 WHERE id = ?", checking))
			.isInstanceOf(DataAccessException.class)
			.hasMessageContaining("ck_account_card_columns");
		assertRejected(send(post("/api/accounts"), """
				{"name": "Cartão", "type": "CREDIT_CARD", "externalRef": "1234"}"""), 422, "agencia-conta-em-cartao");
	}

	@Test
	void aCreditCardIsCreatedWithItsCardsAndPayingAccount() throws Exception {
		long checking = create("""
				{"name": "Corrente", "type": "CHECKING"}""");
		send(post("/api/accounts"), """
				{"name": "Cartão C6", "type": "CREDIT_CARD", "closingDay": 1, "dueDay": 31, "creditLimit": "0.00",
				 "paymentAccountId": %d, "importFormats": ["C6_CARD_PDF"],
				 "cards": [{"lastDigits": "0123", "memberId": %d, "label": "  Físico  "}, {"lastDigits": "4567"}]}"""
			.formatted(checking, this.member)).andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(0))
			.andExpect(jsonPath("$.creditLimit").value("0.00"))
			.andExpect(jsonPath("$.paymentAccountId").value(checking))
			.andExpect(jsonPath("$.cards[*].lastDigits", contains("0123", "4567")))
			.andExpect(jsonPath("$.cards[0].label").value("Físico"))
			.andExpect(jsonPath("$.cards[0].memberId").value(this.member));
	}

	@Test
	void anInvalidFormatIsA400WithTheFieldAndRepeatedDigitsAreA422() throws Exception {
		for (Map.Entry<String, String> invalid : List.of(Map.entry("closingDay", "0"), Map.entry("dueDay", "32"),
				Map.entry("creditLimit", "\"-1.00\""), Map.entry("creditLimit", "\"1,00\""),
				Map.entry("openingBalance", "\"1.5\""))) {
			send(post("/api/accounts"), "{\"name\": \"Cartão\", \"type\": \"CREDIT_CARD\", \"%s\": %s}"
				.formatted(invalid.getKey(), invalid.getValue())).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.type").value("urn:pfm:validacao"))
				.andExpect(jsonPath("$.errors[*].field", contains(invalid.getKey())));
		}
		send(post("/api/accounts"), """
				{"name": "Cartão", "type": "CREDIT_CARD", "cards": [{"lastDigits": "12a4"}]}""")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[*].field", contains("cards[0].lastDigits")));
		send(post("/api/accounts"), """
				{"name": " "}""").andExpect(status().isBadRequest());
		assertRejected(send(post("/api/accounts"), """
				{"name": "Cartão", "type": "CREDIT_CARD",
				 "cards": [{"lastDigits": "1234"}, {"lastDigits": "1234"}]}"""), 422, "final-repetido");
		assertThat(count("account")).isZero();
		assertThat(count("card")).isZero();
	}

	@Test
	void aPatchIsValidatedLikeACreation() throws Exception {
		long card = create("""
				{"name": "Cartão", "type": "CREDIT_CARD", "cards": [{"lastDigits": "1234"}]}""");
		for (Map.Entry<String, String> invalid : List.of(Map.entry("name", "\"  \""), Map.entry("closingDay", "99"),
				Map.entry("dueDay", "0"), Map.entry("creditLimit", "\"-1.00\""),
				Map.entry("openingBalance", "\"1.555\""))) {
			send(patch("/api/accounts/" + card),
					"{\"version\": 0, \"%s\": %s}".formatted(invalid.getKey(), invalid.getValue()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.type").value("urn:pfm:validacao"))
				.andExpect(jsonPath("$.errors[*].field", contains(invalid.getKey())));
		}
		send(patch("/api/accounts/" + card), """
				{"version": 0, "cards": [{"lastDigits": "12a4"}]}""").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[*].field", contains("cards[0].lastDigits")));

		assertThat(version(card)).isZero();
		assertThat(names()).containsExactly("Cartão");
		assertThat(card("1234")).isPositive();
		assertThat(this.jdbc.queryForObject(
				"SELECT COUNT(*) FROM account WHERE closing_day IS NULL AND due_day IS NULL AND credit_limit IS NULL",
				Integer.class))
			.isEqualTo(1);
	}

	@Test
	void anOpeningBalanceNeedsItsDate() throws Exception {
		assertRejected(send(post("/api/accounts"), """
				{"name": "Carteira", "type": "CASH", "openingBalance": "-1.00"}"""), 422, "saldo-sem-data");
		assertThat(count("account")).isZero();

		long id = create("""
				{"name": "Carteira", "type": "CASH", "openingBalance": "0.00"}""");
		assertRejected(send(patch("/api/accounts/" + id), """
				{"version": 0, "openingBalance": "10.00"}"""), 422, "saldo-sem-data");
		send(patch("/api/accounts/" + id), """
				{"version": 0, "openingBalance": "10.00", "openingBalanceDate": "2026-12-01"}""")
			.andExpect(status().isOk());
		// A data já gravada vale para o saldo novo, e não sai enquanto houver saldo.
		send(patch("/api/accounts/" + id), """
				{"version": %d, "openingBalance": "20.00"}""".formatted(version(id))).andExpect(status().isOk());
		assertRejected(send(patch("/api/accounts/" + id), """
				{"version": %d, "openingBalanceDate": null}""".formatted(version(id))), 422, "saldo-sem-data");
		send(patch("/api/accounts/" + id), """
				{"version": %d, "openingBalance": "0.00", "openingBalanceDate": null}""".formatted(version(id)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.openingBalanceDate").doesNotExist());
	}

	@Test
	void aRepeatedNameIsA409() throws Exception {
		create("""
				{"name": "Itaú", "type": "CHECKING"}""");
		long other = create("""
				{"name": "C6", "type": "CHECKING"}""");
		assertRejected(send(post("/api/accounts"), """
				{"name": "itau", "type": "CASH"}"""), 409, "nome-repetido");
		assertRejected(send(patch("/api/accounts/" + other), """
				{"version": 0, "name": "Itaú"}"""), 409, "nome-repetido");
		// O próprio nome não é repetição.
		send(patch("/api/accounts/" + other), """
				{"version": 0, "name": "c6"}""").andExpect(status().isOk());
		assertThat(count("account")).isEqualTo(2);
	}

	@Test
	void anUnknownHolderCardHolderOrPayingAccountSavesNothing() throws Exception {
		assertRejected(send(post("/api/accounts"), """
				{"name": "Corrente", "type": "CHECKING", "holderMemberId": 999999}"""), 422, "membro-nao-encontrado");
		assertRejected(send(post("/api/accounts"), """
				{"name": "Cartão", "type": "CREDIT_CARD", "cards": [{"lastDigits": "1234", "memberId": 999999}]}"""),
				422, "membro-nao-encontrado");
		assertRejected(send(post("/api/accounts"), """
				{"name": "Cartão", "type": "CREDIT_CARD", "paymentAccountId": 999999}"""), 422,
				"conta-pagadora-nao-encontrada");
		assertThat(count("account")).isZero();
	}

	@Test
	void onlyACheckingAccountPaysTheStatement() throws Exception {
		long cash = create("""
				{"name": "Carteira", "type": "CASH"}""");
		assertRejected(send(post("/api/accounts"), """
				{"name": "Cartão", "type": "CREDIT_CARD", "paymentAccountId": %d}""".formatted(cash)), 422,
				"conta-pagadora-nao-corrente");
		long card = create("""
				{"name": "Cartão", "type": "CREDIT_CARD"}""");
		assertRejected(send(patch("/api/accounts/" + card), """
				{"version": 0, "paymentAccountId": %d}""".formatted(card)), 422, "conta-pagadora-nao-corrente");
	}

	@Test
	void theTypeNeverChanges() throws Exception {
		long id = create("""
				{"name": "Corrente", "type": "CHECKING"}""");
		assertRejected(send(patch("/api/accounts/" + id), """
				{"version": 0, "type": "CASH", "name": "Outro"}"""), 422, "tipo-nao-muda");
		send(patch("/api/accounts/" + id), """
				{"version": 0, "type": "CHECKING"}""").andExpect(status().isOk());
		assertThat(names()).containsExactly("Corrente");
		assertThat(this.jdbc.queryForObject("SELECT type FROM account", String.class)).isEqualTo("CHECKING");
	}

	@Test
	void aPatchChangesOnlyWhatCameAndNullClearsTheOptionalFields() throws Exception {
		long checking = create("""
				{"name": "Corrente", "type": "CHECKING"}""");
		long card = create("""
				{"name": "Cartão", "type": "CREDIT_CARD", "institution": "C6", "holderMemberId": %d,
				 "openingBalance": "-50.00", "openingBalanceDate": "2026-12-01", "closingDay": 2, "dueDay": 10,
				 "creditLimit": "5000.00", "paymentAccountId": %d, "importFormats": ["C6_CARD_PDF"],
				 "cards": [{"lastDigits": "1234"}]}""".formatted(this.member, checking));
		this.jdbc.update("UPDATE account SET updated_by_user_id = NULL");

		send(patch("/api/accounts/" + card), """
				{"version": 0, "name": "C6"}""").andExpect(status().isOk())
			.andExpect(jsonPath("$.institution").value("C6"))
			.andExpect(jsonPath("$.holderMemberId").value(this.member))
			.andExpect(jsonPath("$.closingDay").value(2))
			.andExpect(jsonPath("$.creditLimit").value("5000.00"))
			.andExpect(jsonPath("$.openingBalance").value("-50.00"))
			.andExpect(jsonPath("$.importFormats", contains("C6_CARD_PDF")))
			.andExpect(jsonPath("$.cards[*].lastDigits", contains("1234")));
		assertThat(this.jdbc.queryForObject("SELECT updated_by_user_id FROM account WHERE name = 'C6'", Long.class))
			.isEqualTo(this.titular.appUserId());

		send(patch("/api/accounts/" + card), """
				{"version": %d, "institution": null, "holderMemberId": null, "openingBalanceDate": null,
				 "closingDay": null, "dueDay": null, "creditLimit": null, "paymentAccountId": null,
				 "openingBalance": "0.00", "importFormats": [], "cards": []}""".formatted(version(card))).andExpect(status().isOk())
			.andExpect(jsonPath("$.institution").doesNotExist())
			.andExpect(jsonPath("$.holderMemberId").doesNotExist())
			.andExpect(jsonPath("$.openingBalanceDate").doesNotExist())
			.andExpect(jsonPath("$.closingDay").doesNotExist())
			.andExpect(jsonPath("$.creditLimit").doesNotExist())
			.andExpect(jsonPath("$.paymentAccountId").doesNotExist())
			.andExpect(jsonPath("$.importFormats", empty()))
			.andExpect(jsonPath("$.cards", empty()));
		assertThat(count("card")).isZero();
		assertThat(formats()).isEmpty();
	}

	@Test
	void removingACardKeepsTheIdsOfTheOthers() throws Exception {
		long account = create("""
				{"name": "Cartão", "type": "CREDIT_CARD",
				 "cards": [{"lastDigits": "1111"}, {"lastDigits": "2222"}, {"lastDigits": "3333"}]}""");
		long first = card("1111");
		long third = card("3333");

		// Sai o segundo, o primeiro passa a ter os finais dele e entra um novo.
		send(patch("/api/accounts/" + account), """
				{"version": 0, "cards": [{"id": %d, "lastDigits": "2222"}, {"id": %d, "lastDigits": "3333"},
				 {"lastDigits": "1111"}]}""".formatted(first, third)).andExpect(status().isOk())
			.andExpect(jsonPath("$.cards[*].lastDigits", contains("2222", "3333", "1111")));
		assertThat(card("2222")).isEqualTo(first);
		assertThat(card("3333")).isEqualTo(third);
		assertThat(count("card")).isEqualTo(3);

		// Dois cartões trocam de final entre si.
		send(patch("/api/accounts/" + account), """
				{"version": %d, "cards": [{"id": %d, "lastDigits": "3333"}, {"id": %d, "lastDigits": "2222"}]}"""
			.formatted(version(account), first, third)).andExpect(status().isOk());
		assertThat(card("3333")).isEqualTo(first);
		assertThat(card("2222")).isEqualTo(third);

		assertRejected(send(patch("/api/accounts/" + account), """
				{"version": %d, "cards": [{"id": 999999, "lastDigits": "9999"}]}""".formatted(version(account))), 422,
				"cartao-nao-encontrado");
		// O mesmo cartão duas vezes: uma das entradas se perderia.
		assertRejected(send(patch("/api/accounts/" + account), """
				{"version": %d, "cards": [{"id": %d, "lastDigits": "3333"}, {"id": %d, "lastDigits": "4444"}]}"""
			.formatted(version(account), first, first)), 422, "cartao-nao-encontrado");
		assertThat(count("card")).isEqualTo(2);
		assertThat(card("3333")).isEqualTo(first);
	}

	@Test
	void aPdfFormatCanBeReplacedByAnother() throws Exception {
		long card = create("""
				{"name": "Cartão", "type": "CREDIT_CARD", "importFormats": ["ITAU_CARD_PDF"]}""");
		send(patch("/api/accounts/" + card), """
				{"version": 0, "importFormats": ["C6_CARD_PDF"]}""").andExpect(status().isOk())
			.andExpect(jsonPath("$.importFormats", contains("C6_CARD_PDF")));
		assertThat(formats()).containsExactly("C6_CARD_PDF");
	}

	@Test
	void anOldVersionIsA409EvenWhenOnlyCardsOrFormatsChangedBefore() throws Exception {
		long card = create("""
				{"name": "Cartão", "type": "CREDIT_CARD"}""");
		send(patch("/api/accounts/" + card), """
				{"version": 0, "cards": [{"lastDigits": "1234"}]}""").andExpect(status().isOk());
		long afterCards = version(card);
		assertThat(afterCards).isPositive();
		send(patch("/api/accounts/" + card), """
				{"version": %d, "importFormats": ["C6_CARD_PDF"]}""".formatted(afterCards)).andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(Math.toIntExact(afterCards + 1)));

		send(patch("/api/accounts/" + card), """
				{"version": %d, "name": "Outro", "cards": []}""".formatted(afterCards))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.type").value("urn:pfm:conflito"))
			.andExpect(jsonPath("$.detail").value("Os dados mudaram; recarregue a tela."));
		assertThat(names()).containsExactly("Cartão");
		assertThat(count("card")).isEqualTo(1);

		send(patch("/api/accounts/" + card), """
				{"name": "Outro"}""").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[*].field", contains("version")));
	}

	@Test
	void aDeactivatedAccountLeavesTheSelectorsAndAnUnknownIdIsA404() throws Exception {
		long b = create("""
				{"name": "B", "type": "CASH"}""");
		create("""
				{"name": "A", "type": "CASH"}""");
		send(patch("/api/accounts/" + b), """
				{"version": 0, "active": false}""").andExpect(status().isOk());

		this.mvc.perform(get("/api/accounts").with(asTitular()))
			.andExpect(jsonPath("$[*].name", contains("A", "B")));
		this.mvc.perform(get("/api/accounts?active=true").with(asTitular()))
			.andExpect(jsonPath("$[*].name", contains("A")));
		this.mvc.perform(get("/api/accounts/" + b).with(asTitular()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(false));
		assertRejected(this.mvc.perform(get("/api/accounts/999999").with(asTitular())), 404, "conta-nao-encontrada");
		assertRejected(send(patch("/api/accounts/999999"), """
				{"version": 0, "name": "X"}"""), 404, "conta-nao-encontrada");
	}

	@Test
	void aGuardIsAskedAboutFormatsAndOpeningBalanceAndCanRefuse() throws Exception {
		long id = create("""
				{"name": "Corrente", "type": "CHECKING", "importFormats": ["ITAU_CHECKING_PDF"]}""");
		send(patch("/api/accounts/" + id), """
				{"version": 0, "name": "Itaú", "openingBalance": "0.00", "importFormats": ["ITAU_CHECKING_PDF"]}""")
			.andExpect(status().isOk());
		verify(this.guard, never()).refusal(any());

		when(this.guard.refusal(new AccountChange(id, Set.of(ImportFormat.ITAU_CHECKING_PDF), Set.of(), false)))
			.thenReturn(Optional.of("Há importações nesta conta."));
		when(this.guard.refusal(new AccountChange(id, Set.of(ImportFormat.ITAU_CHECKING_PDF),
				Set.of(ImportFormat.ITAU_CHECKING_PDF), true)))
			.thenReturn(Optional.of("O saldo veio da importação."));
		long version = version(id);
		assertRejected(send(patch("/api/accounts/" + id), """
				{"version": %d, "name": "Outro", "importFormats": []}""".formatted(version)), 422, "mudanca-recusada")
			.andExpect(jsonPath("$.detail").value("Há importações nesta conta."));
		for (String opening : List.of("\"openingBalance\": \"1.00\", \"openingBalanceDate\": \"2026-12-01\"",
				"\"openingBalanceDate\": \"2026-12-01\"")) {
			assertRejected(send(patch("/api/accounts/" + id), "{\"version\": %d, %s}".formatted(version, opening)),
					422, "mudanca-recusada")
				.andExpect(jsonPath("$.detail").value("O saldo veio da importação."));
		}
		assertThat(names()).containsExactly("Itaú");
		assertThat(formats()).containsExactly("ITAU_CHECKING_PDF");
		assertThat(version(id)).isEqualTo(version);
		assertThat(this.jdbc.queryForObject("SELECT opening_balance_date FROM account", String.class)).isNull();
	}

	@Test
	void aWriteThatLandsWhileThisOneRunsIsAlsoA409() throws Exception {
		long id = create("""
				{"name": "Corrente", "type": "CHECKING"}""");
		// A porta é chamada depois de a conta ser lida: a outra gravação, em outra conexão, entra nesse intervalo.
		when(this.guard.refusal(any())).thenAnswer(invocation -> {
			CompletableFuture
				.runAsync(() -> this.jdbc.update("UPDATE account SET version = version + 1 WHERE id = ?", id))
				.join();
			return Optional.empty();
		});

		send(patch("/api/accounts/" + id), """
				{"version": 0, "name": "Outro", "importFormats": ["ITAU_CHECKING_PDF"]}""")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.type").value("urn:pfm:conflito"));
		assertThat(names()).containsExactly("Corrente");
		assertThat(formats()).isEmpty();
	}

	@Test
	void theFamiliarReadsButWritesNothing() throws Exception {
		long id = create("""
				{"name": "Corrente", "type": "CHECKING"}""");
		this.mvc.perform(get("/api/accounts").with(asFamiliar())).andExpect(status().isOk());
		this.mvc.perform(get("/api/accounts/" + id).with(asFamiliar())).andExpect(status().isOk());
		for (MockHttpServletRequestBuilder request : List.of(post("/api/accounts"),
				patch("/api/accounts/" + id))) {
			this.mvc
				.perform(request.contentType(MediaType.APPLICATION_JSON)
					.content("{\"name\": \"Outro\", \"type\": \"CASH\", \"version\": 0}")
					.with(asFamiliar())
					.with(csrf().asHeader()))
				.andExpect(status().isForbidden());
		}
		assertThat(names()).containsExactly("Corrente");
	}

	@Test
	void onlyTheAccountPermissionsOpenTheAccountRoutes() throws Exception {
		long id = create("""
				{"name": "Corrente", "type": "CHECKING"}""");
		RequestPostProcessor others = as(Arrays.stream(Permission.values())
			.filter(permission -> !permission.value().startsWith("account:"))
			.toList());
		this.mvc.perform(get("/api/accounts").with(others)).andExpect(status().isForbidden());
		this.mvc.perform(get("/api/accounts/" + id).with(others)).andExpect(status().isForbidden());
		for (MockHttpServletRequestBuilder request : List.of(post("/api/accounts"),
				patch("/api/accounts/" + id))) {
			this.mvc
				.perform(request.contentType(MediaType.APPLICATION_JSON)
					.content("{\"name\": \"Outro\", \"type\": \"CASH\", \"version\": 0}")
					.with(others)
					.with(csrf().asHeader()))
				.andExpect(status().isForbidden());
		}
		assertThat(names()).containsExactly("Corrente");
	}

	private long create(String json) throws Exception {
		String body = send(post("/api/accounts"), json).andExpect(status().isCreated())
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
			.andExpect(jsonPath("$.type").value("urn:pfm:accounts:" + reason))
			.andExpect(jsonPath("$.detail").isNotEmpty());
	}

	private int count(String table) {
		return this.jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
	}

	private List<String> names() {
		return this.jdbc.queryForList("SELECT name FROM account", String.class);
	}

	private List<String> formats() {
		return this.jdbc.queryForList("SELECT format FROM account_import_format", String.class);
	}

	private long version(long account) {
		return this.jdbc.queryForObject("SELECT version FROM account WHERE id = ?", Long.class, account);
	}

	private long card(String lastDigits) {
		return this.jdbc.queryForObject("SELECT id FROM card WHERE last_digits = ?", Long.class, lastDigits);
	}

	private RequestPostProcessor asTitular() {
		return as(Arrays.asList(Permission.values()));
	}

	/** As permissões do perfil {@code familiar} que importam aqui: lê os cadastros e não os grava. */
	private RequestPostProcessor asFamiliar() {
		return as(Arrays.stream(Permission.values())
			.filter(permission -> permission.value().endsWith(":read"))
			.toList());
	}

	private RequestPostProcessor as(List<Permission> permissions) {
		Instant now = Instant.now();
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-titular", "preferred_username", BOOTSTRAP));
		return oidcLogin().oidcUser(new AppOidcUser(
				permissions.stream().map(permission -> new SimpleGrantedAuthority(permission.value())).toList(), token,
				null, this.titular));
	}

}
