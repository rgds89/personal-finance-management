package br.com.personal.finance.archfixtures.compliant.planning.application;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.transaction.annotation.Transactional;
import br.com.personal.finance.archfixtures.compliant.ledger.api.LedgerApi;
import br.com.personal.finance.archfixtures.compliant.platform.api.Gate;
import br.com.personal.finance.archfixtures.compliant.security.api.CurrentUser;

@Transactional
public class Planner {

	LedgerApi ledger;

	Gate gate;

	CurrentUser user;

	LocalDate today(Clock clock) {
		return LocalDate.now(clock);
	}

}
