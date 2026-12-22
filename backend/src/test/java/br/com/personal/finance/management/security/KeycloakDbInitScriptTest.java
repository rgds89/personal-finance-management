package br.com.personal.finance.management.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
 * só com privilégios nesse banco, e o {@code 01-finance-user.sh} limita o usuário da aplicação aos
 * bancos da aplicação (nunca o schema {@code keycloak}); os dois podem rodar de novo sem erro. Roda os
 * scripts do repositório (os mesmos que o entrypoint do MySQL executa no compose; aqui copiados para
 * fora de initdb.d e chamados à mão) em um {@code mysql:8.4} real.
 */
@Testcontainers
class KeycloakDbInitScriptTest {

	private static final String SCRIPT = "/tmp/02-keycloak-db.sh";

	private static final String FINANCE_SCRIPT = "/tmp/01-finance-user.sh";

	// Aspas simples e barra invertida: o script precisa escapar para o literal SQL (um `'` solto quebraria o init).
	private static final String FINANCE_PASSWORD = "fin'ance\\pass\"word";

	private static final String APP_DATABASE = "personal_finance";

	private static final String KEYCLOAK_PASSWORD = "kc\\'test'\\password";

	@Container
	static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
		.withCopyFileToContainer(MountableFile.forHostPath(script("02-keycloak-db.sh"), 0755), SCRIPT)
		.withCopyFileToContainer(MountableFile.forHostPath(script("01-finance-user.sh"), 0755), FINANCE_SCRIPT);

	private static Path script(String name) {
		for (String dir : new String[] { "../docker/mysql/init/", "docker/mysql/init/" }) {
			Path path = Path.of(dir + name);
			if (Files.exists(path)) {
				return path.toAbsolutePath();
			}
		}
		throw new AssertionError("docker/mysql/init/" + name + " não encontrado");
	}

	private static ExecResult runScript() throws Exception {
		return MYSQL.execInContainer("env", "MYSQL_ROOT_PASSWORD=" + MYSQL.getPassword(),
				"KEYCLOAK_DB_PASSWORD=" + KEYCLOAK_PASSWORD, "bash", SCRIPT);
	}

	private static ExecResult runFinanceScript() throws Exception {
		return MYSQL.execInContainer("env", "MYSQL_ROOT_PASSWORD=" + MYSQL.getPassword(), "MYSQL_USER=finance",
				"MYSQL_PASSWORD=" + FINANCE_PASSWORD, "MYSQL_DATABASE=" + APP_DATABASE, "bash", FINANCE_SCRIPT);
	}

	private static Connection connect(String database, String user, String password) throws SQLException {
		return DriverManager.getConnection(
				"jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306) + "/" + database, user, password);
	}

	@Test
	void financeUserSeesOnlyAppSchemasEvenWhenUpgradingFromTheOldGlobalGrant() throws Exception {
		assertThat(runScript().getExitCode()).as("02-keycloak-db.sh").isZero();
		try (Connection root = connect("", "root", MYSQL.getPassword()); Statement statement = root.createStatement()) {
			statement.execute("CREATE DATABASE IF NOT EXISTS `" + APP_DATABASE + "`");
			// estado de um volume criado antes desta correção: o GRANT global do 01-finance-user.sh antigo
			statement.execute("CREATE USER IF NOT EXISTS 'finance'@'%' IDENTIFIED BY 'old-password'");
			statement.execute("GRANT ALL PRIVILEGES ON *.* TO 'finance'@'%' WITH GRANT OPTION");
		}

		assertThat(runFinanceScript().getExitCode()).as("primeira execução").isZero();
		ExecResult second = runFinanceScript();
		assertThat(second.getExitCode()).as("segunda execução: %s", second.getStderr()).isZero();

		try (Connection connection = connect(APP_DATABASE, "finance", FINANCE_PASSWORD);
				Statement statement = connection.createStatement()) {
			assertThat(single(statement, "SHOW DATABASES")).contains("personal_finance_dev").doesNotContain("keycloak", "mysql");
			assertThat(single(statement, "SHOW GRANTS FOR CURRENT_USER()")).noneMatch(g -> g.contains("ON *.*") && g.contains("ALL PRIVILEGES"))
				.noneMatch(g -> g.contains("GRANT OPTION"))
				.anyMatch(g -> g.contains("ON `" + APP_DATABASE + "`.*"))
				.anyMatch(g -> g.contains("ON `personal_finance_dev`.*"));
			assertThatThrownBy(() -> single(statement, "SELECT * FROM keycloak.CREDENTIAL")).isInstanceOf(SQLException.class);
			statement.execute("CREATE TABLE IF NOT EXISTS smoke (id INT)");
			statement.execute("DROP TABLE smoke");
		}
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
