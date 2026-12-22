package br.com.personal.finance.management.platform;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.util.ClassUtils;

/**
 * Trava do AD-19: o backend recusa subir com o devtools no classpath apontando para {@code personal_finance}, o
 * banco do uso real. O devtools reinicia a aplicação a cada recompilação e derrubaria a sessão; além disso, o
 * desenvolvimento aplica changesets ainda não revisados. Roda ao preparar o ambiente, antes do datasource e do
 * Liquibase, e é registrada em {@code META-INF/spring.factories}. O jar do uso real não leva o devtools
 * ({@code optional}), então só o {@code spring-boot:run} e a IDE esbarram nela. Com o perfil {@code test} não age.
 */
public class DevtoolsRealDatabaseGuard implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

	static final String REAL_DATABASE = "personal_finance";

	private static final String DEVTOOLS_CLASS = "org.springframework.boot.devtools.restart.Restarter";

	@Override
	public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
		Environment environment = event.getEnvironment();
		if (environment.acceptsProfiles(Profiles.of("test"))) {
			// Os testes usam o MySQL do Testcontainers (AD-11), nunca o banco do .env.
			return;
		}
		boolean devtools = ClassUtils.isPresent(DEVTOOLS_CLASS, getClass().getClassLoader());
		verify(environment.getProperty("spring.datasource.url"), devtools);
	}

	/** Roda depois do carregamento do {@code application.yaml} e do {@code .env}. */
	@Override
	public int getOrder() {
		return Ordered.LOWEST_PRECEDENCE;
	}

	static void verify(String datasourceUrl, boolean devtoolsOnClasspath) {
		if (devtoolsOnClasspath && REAL_DATABASE.equals(databaseOf(datasourceUrl))) {
			throw new IllegalStateException("O devtools está no classpath e o banco é '" + REAL_DATABASE
					+ "' (uso real). Para desenvolver, use scripts/dev.sh (banco personal_finance_dev); "
					+ "para o uso real, scripts/iniciar.sh (jar empacotado, sem devtools).");
		}
	}

	/** Nome do banco na URL JDBC ({@code jdbc:mysql://host:porta/banco?opções}); {@code null} se não houver. */
	static String databaseOf(String url) {
		if (url == null) {
			return null;
		}
		int query = url.indexOf('?');
		String base = query < 0 ? url : url.substring(0, query);
		int slash = base.lastIndexOf('/');
		return slash < 0 || slash == base.length() - 1 ? null : base.substring(slash + 1);
	}

}
