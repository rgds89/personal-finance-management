package br.com.personal.finance.archfixtures.sql.ledger.application;

import java.sql.DriverManager;

public class DriverLookup {

	Object drivers() {
		return DriverManager.getDrivers();
	}

}
