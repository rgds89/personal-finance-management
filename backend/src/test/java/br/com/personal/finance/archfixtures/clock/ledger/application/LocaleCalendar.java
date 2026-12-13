package br.com.personal.finance.archfixtures.clock.ledger.application;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;

public class LocaleCalendar {

	Calendar now() {
		return new GregorianCalendar(Locale.ROOT);
	}

}
