package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.time.LocalDateTime;
import java.time.ZoneId;

public class ZonedNow {

	LocalDateTime now() {
		return LocalDateTime.now(ZoneId.of("UTC"));
	}

}
