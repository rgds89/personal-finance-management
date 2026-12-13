package br.com.personal.finance.archfixtures.compliant.insights.application;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

public class Dashboard {

	JdbcClient jdbc;

	@Transactional(readOnly = true)
	public void read() {
	}

}
