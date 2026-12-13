package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.util.Calendar;
import java.util.GregorianCalendar;

public class GregorianInstance {

	Calendar now() {
		return GregorianCalendar.getInstance();
	}

}
