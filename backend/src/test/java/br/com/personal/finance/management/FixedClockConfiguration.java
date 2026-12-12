package br.com.personal.finance.management;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Fixa o {@link Clock} dos testes (AD-9): created_at e last_login_at vêm daqui, nunca do relógio da máquina. */
@TestConfiguration(proxyBeanMethods = false)
public class FixedClockConfiguration {

	public static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

	public static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 30, 0);

	@Bean
	@Primary
	Clock fixedClock() {
		return Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
	}

}
