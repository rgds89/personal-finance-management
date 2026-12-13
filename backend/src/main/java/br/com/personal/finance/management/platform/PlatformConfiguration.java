package br.com.personal.finance.management.platform;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Liga o agendamento dos jobs (AD-10) e o bloqueio de escrita durante a subida (AD-17). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class PlatformConfiguration implements WebMvcConfigurer {

	/** Opcional: o slice {@code @WebMvcTest} carrega esta configuração sem o {@link JobRunner}. */
	private final ObjectProvider<JobRunner> jobRunner;

	PlatformConfiguration(ObjectProvider<JobRunner> jobRunner) {
		this.jobRunner = jobRunner;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		jobRunner.ifAvailable(
				runner -> registry.addInterceptor(new StartupWriteInterceptor(runner)).addPathPatterns("/api/**"));
	}

}
