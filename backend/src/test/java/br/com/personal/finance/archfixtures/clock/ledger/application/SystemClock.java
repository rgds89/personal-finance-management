package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.time.Clock;

public class SystemClock {

	Clock now() {
		return Clock.systemDefaultZone();
	}

}
