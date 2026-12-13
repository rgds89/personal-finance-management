package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.time.LocalDateTime;
import org.hibernate.annotations.CurrentTimestamp;

public class CurrentStamp {

	@CurrentTimestamp
	LocalDateTime at;

}
