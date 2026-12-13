package br.com.personal.finance.archfixtures.cron.planning.application;

import org.springframework.scheduling.annotation.Scheduled;

public class CronInAnotherZone {

	@Scheduled(cron = "0 0 3 * * *", zone = "UTC")
	void run() {
	}

}
