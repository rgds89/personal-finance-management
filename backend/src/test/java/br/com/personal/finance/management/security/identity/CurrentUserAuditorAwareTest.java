package br.com.personal.finance.management.security.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.test.context.ActiveProfiles;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;

/** Autoria das gravações (AD-3): o id do {@code app_user} da sessão, ou nulo sem usuário, no MySQL real. */
@SpringBootTest
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
class CurrentUserAuditorAwareTest {

	@Autowired
	AuditProbeRepository probes;

	@Autowired
	JdbcTemplate jdbc;

	private long roger;

	private long thaisa;

	@BeforeEach
	void createUsers() {
		cleanTables();
		this.roger = appUser("roger-test");
		this.thaisa = appUser("thaisa-test");
	}

	@AfterEach
	void cleanTables() {
		SecurityContextHolder.clearContext();
		this.jdbc.update("DELETE FROM household_member");
		this.jdbc.update("DELETE FROM user_login");
		this.jdbc.update("DELETE FROM app_user");
	}

	private long appUser(String username) {
		this.jdbc.update("INSERT INTO app_user (username, active, created_at, updated_at) VALUES (?, TRUE, ?, ?)", username,
				FixedClockConfiguration.NOW, FixedClockConfiguration.NOW);
		return this.jdbc.queryForObject("SELECT id FROM app_user WHERE username = ?", Long.class, username);
	}

	private static void loginAs(long appUserId, String username) {
		Instant now = Instant.parse("2026-12-13T12:00:00Z");
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60),
				Map.of("sub", "sub-" + appUserId, "preferred_username", username));
		List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("member:write"));
		AppOidcUser principal = new AppOidcUser(authorities, token, null, new LinkedUser(appUserId, username, null));
		SecurityContextHolder.getContext()
			.setAuthentication(new OAuth2AuthenticationToken(principal, authorities, "keycloak"));
	}

	private Map<String, Object> row(String name) {
		return this.jdbc.queryForMap(
				"SELECT created_by_user_id, updated_by_user_id FROM household_member WHERE name = ?", name);
	}

	@Test
	void anAuthenticatedWriteFillsTheCreatorAndTheLastModifier() {
		loginAs(this.roger, "roger-test");

		this.probes.saveAndFlush(new AuditProbe("Ana"));

		assertThat(row("Ana")).containsEntry("created_by_user_id", this.roger)
			.containsEntry("updated_by_user_id", this.roger);
	}

	@Test
	void anotherUserUpdatingKeepsTheCreatorAndChangesTheLastModifier() {
		loginAs(this.roger, "roger-test");
		AuditProbe probe = this.probes.saveAndFlush(new AuditProbe("Ana"));
		loginAs(this.thaisa, "thaisa-test");

		probe.rename("Ana Maria");
		this.probes.saveAndFlush(probe);

		assertThat(row("Ana Maria")).containsEntry("created_by_user_id", this.roger)
			.containsEntry("updated_by_user_id", this.thaisa);
	}

	@Test
	void anUpdateWithoutAUserKeepsTheLastModifierOfTheUserWhoWroteBefore() {
		loginAs(this.roger, "roger-test");
		AuditProbe probe = this.probes.saveAndFlush(new AuditProbe("Ana"));
		SecurityContextHolder.clearContext();

		probe.rename("Ana Maria");
		this.probes.saveAndFlush(probe);

		assertThat(row("Ana Maria")).containsEntry("created_by_user_id", this.roger)
			.containsEntry("updated_by_user_id", this.roger);
	}

	@Test
	void withoutAUserTheAuthorColumnsStayNull() {
		this.probes.saveAndFlush(new AuditProbe("Ana"));

		assertThat(row("Ana").values()).containsOnlyNulls();
	}

}
