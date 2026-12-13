package br.com.personal.finance.archfixtures.compliant.ledger.application;

import java.util.Calendar;
import java.util.GregorianCalendar;

public class FixedDate {

	Calendar opening() {
		return new GregorianCalendar(2026, Calendar.JANUARY, 1);
	}

}
