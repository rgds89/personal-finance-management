package br.com.personal.finance.management.platform;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.time.temporal.TemporalAccessor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Única fonte de "hoje" (AD-9): o {@link Clock} em {@code America/Sao_Paulo} e a auditoria do JPA
 * que lê dele. Nenhuma migration usa {@code DEFAULT CURRENT_TIMESTAMP}; os testes substituem o {@code Clock}.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(dateTimeProviderRef = "clockDateTimeProvider")
class ClockConfiguration {

	static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

	@Bean
	Clock clock() {
		return Clock.system(ZONE);
	}

	@Bean
	DateTimeProvider clockDateTimeProvider(Clock clock) {
		return () -> Optional.<TemporalAccessor>of(LocalDateTime.now(clock));
	}

}
