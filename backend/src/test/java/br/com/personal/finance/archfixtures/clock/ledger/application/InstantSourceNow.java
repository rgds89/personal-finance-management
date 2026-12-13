package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.time.InstantSource;

public class InstantSourceNow {

	InstantSource now() {
		return InstantSource.system();
	}

}
