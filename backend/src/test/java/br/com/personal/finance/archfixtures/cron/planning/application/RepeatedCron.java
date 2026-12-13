package br.com.personal.finance.archfixtures.cron.planning.application;

import org.springframework.scheduling.annotation.Scheduled;

public class RepeatedCron {

	@Scheduled(cron = "0 0 3 * * *")
	@Scheduled(cron = "0 0 4 * * *")
	void run() {
	}

}
