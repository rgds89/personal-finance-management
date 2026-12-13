package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.time.Instant;
import java.util.function.Supplier;

public class ReferenceNow {

	Supplier<Instant> now() {
		return Instant::now;
	}

}
