package br.com.personal.finance.management.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/**
 * O bean de produção do {@link Clock}: todo teste Spring o substitui pelo {@code FixedClockConfiguration},
 * então só aqui se prova que o fuso de produção é {@code America/Sao_Paulo} (AD-9).
 */
class ClockConfigurationTest {

	private final ClockConfiguration configuration = new ClockConfiguration();

	@Test
	void clockDeProducaoUsaOFusoDeSaoPaulo() {
		assertThat(configuration.clock().getZone()).isEqualTo(ZoneId.of("America/Sao_Paulo"));
	}

	@Test
	void auditoriaLeODataHoraDoClock() {
		Clock fixo = Clock.fixed(java.time.Instant.parse("2026-12-11T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));

		var agora = configuration.clockDateTimeProvider(fixo).getNow();

		assertThat(agora).contains(LocalDateTime.of(2026, 12, 11, 12, 0));
	}

}
