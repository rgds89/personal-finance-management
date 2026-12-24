package br.com.personal.finance.management;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;

/**
 * MySQL real dos testes (AD-11): mesma imagem do compose, sem H2. Um container
 * só para todos os contextos Spring, com um banco novo para cada um.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	// Cada contexto em cache segura o seu pool: o limite padrão (151) não basta.
	private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
		.withCommand("--max-connections=500");

	private static final AtomicInteger DATABASES = new AtomicInteger();

	@Bean
	JdbcConnectionDetails mysqlConnectionDetails() throws SQLException {
		// Sem efeito se já estiver no ar; o Ryuk o remove no fim da execução.
		MYSQL.start();
		String database = "context_" + DATABASES.incrementAndGet();
		// Nos containers do Testcontainers a senha do root é a do usuário.
		try (Connection root = DriverManager.getConnection(MYSQL.getJdbcUrl(), "root", MYSQL.getPassword());
				Statement statement = root.createStatement()) {
			statement.execute("CREATE DATABASE " + database);
			statement.execute("GRANT ALL ON " + database + ".* TO '" + MYSQL.getUsername() + "'@'%'");
		}
		String url = "jdbc:mysql://%s:%d/%s".formatted(MYSQL.getHost(), MYSQL.getMappedPort(MySQLContainer.MYSQL_PORT),
				database);
		return new JdbcConnectionDetails() {

			@Override
			public String getJdbcUrl() {
				return url;
			}

			@Override
			public String getUsername() {
				return MYSQL.getUsername();
			}

			@Override
			public String getPassword() {
				return MYSQL.getPassword();
			}

		};
	}

}
