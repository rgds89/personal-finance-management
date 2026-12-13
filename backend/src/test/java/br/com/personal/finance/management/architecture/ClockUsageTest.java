package br.com.personal.finance.management.architecture;

import static br.com.personal.finance.management.architecture.ModuleBoundariesTest.PRODUCTION;

import org.junit.jupiter.api.Test;

/** "Hoje" tem uma fonte só (AD-9). */
class ClockUsageTest {

	private final ArchitectureRules rules = new ArchitectureRules(ModuleBoundariesTest.ROOT);

	@Test
	void dateAndTimeComeOnlyFromTheClock() {
		this.rules.timeOnlyFromTheClock().check(PRODUCTION);
	}

	@Test
	void everyCronDeclaresTheZone() {
		this.rules.scheduledCronDeclaresTheZone().check(PRODUCTION);
	}

}
