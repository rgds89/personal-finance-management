package br.com.personal.finance.management.security.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.security.identity.AppUser;
import br.com.personal.finance.management.security.identity.AppUserRepository;
import br.com.personal.finance.management.security.identity.LinkedUser;
import br.com.personal.finance.management.security.identity.LoginRejectedException;
import br.com.personal.finance.management.security.identity.UserLogin;
import br.com.personal.finance.management.security.identity.UserLoginRepository;

/** Vínculo do login (AD-4, passos 1 a 4) no MySQL real, com o Clock fixo. */
@SpringBootTest
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
@Transactional
class IdentityLinkServiceTest {

	private static final String ISSUER = "http://localhost:8180/realms/finance";

	private static final String BOOTSTRAP = "roger-test";

	@Autowired
	IdentityLinkService service;

	@Autowired
	AppUserRepository users;

	@Autowired
	UserLoginRepository logins;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	EntityManager entityManager;

	@Test
	void firstLoginOfBootstrapUsernameCreatesAppUserAndUserLoginWithClockTime() {
		LinkedUser linked = service.link(ISSUER, "sub-1", "Roger-Test", BOOTSTRAP);

		assertThat(linked.username()).isEqualTo("roger-test");
		assertThat(linked.memberId()).isNull();
		AppUser user = users.findById(linked.appUserId()).orElseThrow();
		assertThat(user.isActive()).isTrue();
		assertThat(user.getCreatedAt()).isEqualTo(FixedClockConfiguration.NOW);
		assertThat(user.getUpdatedAt()).isEqualTo(FixedClockConfiguration.NOW);
		UserLogin login = logins.findByIssuerAndSubject(ISSUER, "sub-1").orElseThrow();
		assertThat(login.getAppUserId()).isEqualTo(user.getId());
		assertThat(login.getCreatedAt()).isEqualTo(FixedClockConfiguration.NOW);
		assertThat(login.getLastLoginAt()).isEqualTo(FixedClockConfiguration.NOW);
	}

	@Test
	void bootstrapUsernameFromTheEnvIsComparedWithoutSpacesOrCase() {
		LinkedUser linked = service.link(ISSUER, "sub-1", "roger-test", "  Roger-Test \t");

		assertThat(linked.username()).isEqualTo("roger-test");
	}

	@Test
	void nextLoginTouchesLastLoginAndCreatesNothing() {
		LinkedUser first = service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);
		logins.findByIssuerAndSubject(ISSUER, "sub-1").orElseThrow().registerLogin(LocalDateTime.of(2020, 1, 1, 0, 0));
		logins.flush();

		LinkedUser second = service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);

		assertThat(second.appUserId()).isEqualTo(first.appUserId());
		assertThat(users.count()).isEqualTo(1);
		assertThat(logins.count()).isEqualTo(1);
		assertThat(logins.findByIssuerAndSubject(ISSUER, "sub-1").orElseThrow().getLastLoginAt())
			.isEqualTo(FixedClockConfiguration.NOW);
	}

	@Test
	void inactiveAppUserIsRejectedEvenWithExistingLogin() {
		service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);
		logins.flush();
		jdbc.update("UPDATE app_user SET active = FALSE");
		entityManager.clear();

		assertThatThrownBy(() -> service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP))
			.isInstanceOfSatisfying(LoginRejectedException.class,
					e -> assertThat(e.reason()).isEqualTo(LoginRejectedException.USER_INACTIVE));
	}

	@Test
	void unknownUsernameIsRejectedAndNothingIsCreated() {
		assertThatThrownBy(() -> service.link(ISSUER, "sub-9", "thaisa", BOOTSTRAP))
			.isInstanceOfSatisfying(LoginRejectedException.class,
					e -> assertThat(e.reason()).isEqualTo(LoginRejectedException.USER_NOT_REGISTERED));
		assertThat(users.count()).isZero();
		assertThat(logins.count()).isZero();
	}

	@Test
	void bootstrapUsernameWithAnotherSubjectIsRejectedOnceAppUserIsNotEmpty() {
		service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);
		logins.flush();

		// O app_user do bootstrap já está ligado a um sub: outra conta com o mesmo username não o assume.
		assertThatThrownBy(() -> service.link(ISSUER, "sub-other", BOOTSTRAP, BOOTSTRAP))
			.isInstanceOfSatisfying(LoginRejectedException.class,
					e -> assertThat(e.reason()).isEqualTo(LoginRejectedException.LOGIN_FAILED));
		assertThat(logins.count()).isEqualTo(1);
	}

	@Test
	void preRegisteredActiveAppUserIsLinkedOnTheFirstLoginAndNextLoginsFindTheLogin() {
		long id = preRegister("thaisa-test", true);

		LinkedUser linked = service.link(ISSUER, "sub-t", "Thaisa-Test", BOOTSTRAP);

		assertThat(linked.appUserId()).isEqualTo(id);
		assertThat(linked.username()).isEqualTo("thaisa-test");
		UserLogin login = logins.findByIssuerAndSubject(ISSUER, "sub-t").orElseThrow();
		assertThat(login.getAppUserId()).isEqualTo(id);
		assertThat(login.getLastLoginAt()).isEqualTo(FixedClockConfiguration.NOW);
		assertThat(users.count()).isEqualTo(1);
		logins.flush();
		assertThat(service.link(ISSUER, "sub-t", "thaisa-test", BOOTSTRAP).appUserId()).isEqualTo(id);
		assertThat(logins.count()).isEqualTo(1);
	}

	@Test
	void preRegisteredUserIsLinkedEvenWhenAnotherUserAlreadyLoggedIn() {
		service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);
		long id = preRegister("thaisa-test", true);

		assertThat(service.link(ISSUER, "sub-t", "thaisa-test", BOOTSTRAP).appUserId()).isEqualTo(id);
		assertThat(logins.count()).isEqualTo(2);
	}

	@Test
	void preRegisteredButInactiveAppUserIsRejectedAsInactiveAndNothingIsLinked() {
		preRegister("thaisa-test", false);

		assertThatThrownBy(() -> service.link(ISSUER, "sub-t", "thaisa-test", BOOTSTRAP))
			.isInstanceOfSatisfying(LoginRejectedException.class,
					e -> assertThat(e.reason()).isEqualTo(LoginRejectedException.USER_INACTIVE));
		assertThat(logins.count()).isZero();
	}

	@Test
	void usernameWithoutAppUserIsNotRegisteredEvenWhenOthersExist() {
		preRegister("thaisa-test", true);

		assertThatThrownBy(() -> service.link(ISSUER, "sub-x", "outra-pessoa", BOOTSTRAP))
			.isInstanceOfSatisfying(LoginRejectedException.class,
					e -> assertThat(e.reason()).isEqualTo(LoginRejectedException.USER_NOT_REGISTERED));
		assertThat(logins.count()).isZero();
	}

	@Test
	void anAppUserLinkedInAnotherIssuerIsStillLinkedByUsernameInTheConfiguredOne() {
		long id = preRegister("thaisa-test", true);
		jdbc.update("INSERT INTO user_login (app_user_id, issuer, subject, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
				id, "http://outro/realms/finance", "sub-old", FixedClockConfiguration.NOW, FixedClockConfiguration.NOW);

		assertThat(service.link(ISSUER, "sub-t", "thaisa-test", BOOTSTRAP).appUserId()).isEqualTo(id);
	}

	private long preRegister(String username, boolean active) {
		jdbc.update("INSERT INTO app_user (username, active, created_at, updated_at) VALUES (?, ?, ?, ?)", username,
				active, FixedClockConfiguration.NOW, FixedClockConfiguration.NOW);
		return jdbc.queryForObject("SELECT id FROM app_user WHERE username = ?", Long.class, username);
	}

	@Test
	void bootstrapRowsFollowTheModelConstraints() {
		service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);
		logins.flush();

		List<Map<String, Object>> rows = jdbc.queryForList(
				"SELECT member_id, created_by_user_id, updated_by_user_id FROM app_user");
		assertThat(rows).hasSize(1);
		assertThat(rows.get(0).values()).containsOnlyNulls();
	}

}
