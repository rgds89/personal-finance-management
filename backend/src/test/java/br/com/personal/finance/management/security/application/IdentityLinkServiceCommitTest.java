package br.com.personal.finance.management.security.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;

/**
 * O que {@code link()} grava de fato. Sem {@code @Transactional} na classe: a transação é a do serviço, e as
 * colunas são lidas por JDBC, não pela entidade gerenciada (que mascararia a falta do commit ou do flush).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
class IdentityLinkServiceCommitTest {

	private static final String ISSUER = "http://localhost:8180/realms/finance";

	private static final String BOOTSTRAP = "roger-test";

	@Autowired
	IdentityLinkService service;

	@Autowired
	JdbcTemplate jdbc;

	@BeforeEach
	@AfterEach
	void cleanTables() {
		jdbc.update("DELETE FROM user_login");
		jdbc.update("DELETE FROM app_user");
	}

	@Test
	void firstLoginCommitsBothRowsWithTheClockTime() {
		service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);

		assertThat(at("SELECT created_at FROM app_user")).isEqualTo(FixedClockConfiguration.NOW);
		assertThat(at("SELECT updated_at FROM app_user")).isEqualTo(FixedClockConfiguration.NOW);
		assertThat(at("SELECT created_at FROM user_login")).isEqualTo(FixedClockConfiguration.NOW);
		assertThat(at("SELECT updated_at FROM user_login")).isEqualTo(FixedClockConfiguration.NOW);
		assertThat(at("SELECT last_login_at FROM user_login")).isEqualTo(FixedClockConfiguration.NOW);
	}

	@Test
	void nextLoginCommitsTheNewLastLoginAtAndCreatesNothing() {
		service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);
		jdbc.update("UPDATE user_login SET last_login_at = ?", LocalDateTime.of(2020, 1, 1, 0, 0));

		service.link(ISSUER, "sub-1", BOOTSTRAP, BOOTSTRAP);

		assertThat(at("SELECT last_login_at FROM user_login")).isEqualTo(FixedClockConfiguration.NOW);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_login", Integer.class)).isEqualTo(1);
	}

	private LocalDateTime at(String sql) {
		return jdbc.queryForObject(sql, LocalDateTime.class);
	}

}
