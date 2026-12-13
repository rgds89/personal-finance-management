package br.com.personal.finance.archfixtures.cron.planning.application;

import org.springframework.scheduling.annotation.Scheduled;

public class CronWithoutZone {

	@Scheduled(cron = "0 0 3 * * *")
	void run() {
	}

}
