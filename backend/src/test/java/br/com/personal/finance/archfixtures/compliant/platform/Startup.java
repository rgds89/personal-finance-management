package br.com.personal.finance.archfixtures.compliant.platform;

import java.time.LocalDateTime;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;

public class Startup {

	@EventListener(ApplicationReadyEvent.class)
	@Scheduled(cron = "0 5 0 * * *", zone = "America/Sao_Paulo")
	LocalDateTime run() {
		return LocalDateTime.now();
	}

}
