package br.com.personal.finance.management.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * AD-16 do spine de segurança: o {@code 02-keycloak-db.sh} cria o banco e o usuário {@code keycloak}
 * só com privilégios nesse banco, e pode rodar de novo sem erro. Roda o script do repositório
 * (o mesmo que o entrypoint do MySQL executa no compose; aqui copiado para fora de initdb.d e chamado à mão) em um {@code mysql:8.4} real.
 */
@Testcontainers
class KeycloakDbInitScriptTest {

	private static final String SCRIPT = "/tmp/02-keycloak-db.sh";

	private static final String KEYCLOAK_PASSWORD = "kc-test-password";

	@Container
	static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
		.withCopyFileToContainer(MountableFile.forHostPath(script(), 0755), SCRIPT);

	private static Path script() {
		for (String candidate : new String[] { "../docker/mysql/init/02-keycloak-db.sh", "docker/mysql/init/02-keycloak-db.sh" }) {
			Path path = Path.of(candidate);
			if (Files.exists(path)) {
				return path.toAbsolutePath();
			}
		}
		throw new AssertionError("docker/mysql/init/02-keycloak-db.sh não encontrado");
	}

	private static ExecResult runScript() throws Exception {
		return MYSQL.execInContainer("env", "MYSQL_ROOT_PASSWORD=" + MYSQL.getPassword(),
				"KEYCLOAK_DB_PASSWORD=" + KEYCLOAK_PASSWORD, "bash", SCRIPT);
	}

	@Test
	void createsKeycloakUserLimitedToKeycloakSchemaAndIsIdempotent() throws Exception {
		assertThat(runScript().getExitCode()).as("primeira execução").isZero();
		ExecResult second = runScript();
		assertThat(second.getExitCode()).as("segunda execução: %s", second.getStderr()).isZero();

		String url = "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306) + "/keycloak";
		try (Connection connection = DriverManager.getConnection(url, "keycloak", KEYCLOAK_PASSWORD);
				Statement statement = connection.createStatement()) {
			assertThat(single(statement, "SELECT DEFAULT_CHARACTER_SET_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = 'keycloak'"))
				.contains("utf8mb4");
			assertThat(single(statement, "SHOW GRANTS FOR CURRENT_USER()")).hasSize(2);
			assertThat(single(statement, "SHOW GRANTS FOR CURRENT_USER()").get(1)).contains("ON `keycloak`.*");
			assertThat(single(statement, "SHOW DATABASES")).doesNotContain("mysql", MYSQL.getDatabaseName());
		}
	}

	private static List<String> single(Statement statement, String sql) throws SQLException {
		List<String> rows = new ArrayList<>();
		try (ResultSet rs = statement.executeQuery(sql)) {
			while (rs.next()) {
				rows.add(rs.getString(1));
			}
		}
		return rows;
	}

}
