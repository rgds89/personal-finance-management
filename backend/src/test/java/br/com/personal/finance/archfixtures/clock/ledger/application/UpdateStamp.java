package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.time.LocalDateTime;
import org.hibernate.annotations.UpdateTimestamp;

public class UpdateStamp {

	@UpdateTimestamp
	LocalDateTime at;

}
