package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;

public class CreationStamp {

	@CreationTimestamp
	LocalDateTime at;

}
