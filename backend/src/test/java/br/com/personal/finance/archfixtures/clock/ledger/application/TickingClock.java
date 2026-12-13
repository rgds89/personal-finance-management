package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.time.Clock;
import java.time.ZoneId;

public class TickingClock {

	Clock now() {
		return Clock.tickSeconds(ZoneId.of("UTC"));
	}

}
