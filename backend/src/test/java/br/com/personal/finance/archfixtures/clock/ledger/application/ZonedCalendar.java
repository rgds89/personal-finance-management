package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

public class ZonedCalendar {

	Calendar now() {
		return new GregorianCalendar(TimeZone.getTimeZone("UTC"));
	}

}
