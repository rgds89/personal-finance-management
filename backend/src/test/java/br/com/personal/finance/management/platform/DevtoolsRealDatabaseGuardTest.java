package br.com.personal.finance.management.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.env.MockEnvironment;

/** AD-19: o devtools não sobe sobre o banco do uso real. */
class DevtoolsRealDatabaseGuardTest {

	private static final String URL = "jdbc:mysql://localhost:3307/%s?serverTimezone=America/Sao_Paulo&useSSL=false";

	@Test
	void refusesDevtoolsOnTheRealDatabase() {
		assertThatThrownBy(() -> DevtoolsRealDatabaseGuard.verify(URL.formatted("personal_finance"), true))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("scripts/dev.sh");
	}

	@Test
	void acceptsDevtoolsOnTheDevelopmentDatabase() {
		assertThatCode(() -> DevtoolsRealDatabaseGuard.verify(URL.formatted("personal_finance_dev"), true))
			.doesNotThrowAnyException();
	}

	@Test
	void acceptsThePackagedJarWithoutDevtoolsOnTheRealDatabase() {
		assertThatCode(() -> DevtoolsRealDatabaseGuard.verify(URL.formatted("personal_finance"), false))
			.doesNotThrowAnyException();
	}

	@Test
	void readsTheDatabaseNameFromTheUrl() {
		assertThat(DevtoolsRealDatabaseGuard.databaseOf("jdbc:mysql://h:3306/personal_finance")).isEqualTo("personal_finance");
		assertThat(DevtoolsRealDatabaseGuard.databaseOf(URL.formatted("x"))).isEqualTo("x");
		assertThat(DevtoolsRealDatabaseGuard.databaseOf("jdbc:mysql://h:3306/")).isNull();
		assertThat(DevtoolsRealDatabaseGuard.databaseOf(null)).isNull();
	}

	@Test
	void listenerStandsDownUnderTheTestProfile() {
		MockEnvironment environment = new MockEnvironment()
			.withProperty("spring.datasource.url", "jdbc:mysql://localhost:3307/personal_finance");
		environment.setActiveProfiles("test");
		ApplicationEnvironmentPreparedEvent event = mock(ApplicationEnvironmentPreparedEvent.class);
		when(event.getEnvironment()).thenReturn(environment);

		assertThatCode(() -> new DevtoolsRealDatabaseGuard().onApplicationEvent(event)).doesNotThrowAnyException();
	}

	@Test
	void listenerReadsTheResolvedUrlFromTheEnvironment() {
		// o devtools está no classpath dos testes: o ambiente com o banco real tem de ser recusado
		MockEnvironment environment = new MockEnvironment().withProperty("MYSQL_DATABASE", "personal_finance")
			.withProperty("spring.datasource.url", "jdbc:mysql://localhost:3307/${MYSQL_DATABASE}");
		ApplicationEnvironmentPreparedEvent event = mock(ApplicationEnvironmentPreparedEvent.class);
		when(event.getEnvironment()).thenReturn(environment);

		assertThatThrownBy(() -> new DevtoolsRealDatabaseGuard().onApplicationEvent(event))
			.isInstanceOf(IllegalStateException.class);
	}

	// Sobe uma aplicação mínima de verdade (sem o perfil `test`), para provar o META-INF/spring.factories e a ordem:
	// a trava age antes do datasource e do Liquibase, então não precisa de banco. A URL vai como argumento, que vale
	// mais que o application.yaml e o .env.
	@Test
	void springFactoriesRegistersTheGuardSoTheRealApplicationRefusesTheRealDatabase() {
		assertThatThrownBy(() -> run("jdbc:mysql://localhost:3307/personal_finance"))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("scripts/dev.sh");
	}

	@Test
	void springFactoriesRegistersTheGuardWithoutBlockingTheDevelopmentDatabase() {
		try (ConfigurableApplicationContext context = run("jdbc:mysql://localhost:3307/personal_finance_dev")) {
			assertThat(context.isActive()).isTrue();
		}
	}

	// Sem `spring.datasource.url` no argumento: a URL só existe depois do application.yaml
	// (`${MYSQL_DATABASE:personal_finance}`), então isto prova que a trava roda depois do carregamento da configuração
	// (getOrder). Se rodasse antes, leria null e deixaria o banco real passar.
	@Test
	void guardRunsAfterTheConfigurationIsLoadedSoItSeesTheUrlBuiltFromTheYaml() {
		assertThatThrownBy(() -> runWithArgs("--MYSQL_DATABASE=personal_finance")).isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("scripts/dev.sh");
	}

	@Test
	void guardLetsTheYamlUrlThroughWhenItPointsToTheDevelopmentDatabase() {
		try (ConfigurableApplicationContext context = runWithArgs("--MYSQL_DATABASE=personal_finance_dev")) {
			assertThat(context.isActive()).isTrue();
		}
	}

	private static ConfigurableApplicationContext run(String datasourceUrl) {
		return runWithArgs("--spring.datasource.url=" + datasourceUrl);
	}

	private static ConfigurableApplicationContext runWithArgs(String... args) {
		return new SpringApplicationBuilder(MinimalApplication.class).web(WebApplicationType.NONE)
			.bannerMode(org.springframework.boot.Banner.Mode.OFF)
			.run(withoutTestProfile(args));
	}

	private static String[] withoutTestProfile(String[] args) {
		java.util.List<String> all = new java.util.ArrayList<>(java.util.List.of(args));
		if (all.stream().noneMatch(a -> a.startsWith("--spring.profiles.active"))) {
			all.add("--spring.profiles.active=");
		}
		return all.toArray(String[]::new);
	}

	@Configuration(proxyBeanMethods = false)
	static class MinimalApplication {

	}

}
