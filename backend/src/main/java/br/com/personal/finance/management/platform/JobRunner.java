package br.com.personal.finance.management.platform;

import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import br.com.personal.finance.management.platform.api.Job;
import br.com.personal.finance.management.platform.api.JobTrigger;
import br.com.personal.finance.management.platform.api.WriteGate;

/**
 * Único executor dos jobs (AD-10): na subida e uma vez por dia, na ordem de {@code JobStage}, com o
 * {@link WriteGate} tomado durante a rodada. Um job que falha vai para o log e não para os seguintes; ele tenta de
 * novo na próxima rodada. Com {@code app.jobs.enabled=false} nada roda sozinho.
 */
@Component
class JobRunner {

	private static final Logger log = LoggerFactory.getLogger(JobRunner.class);

	private final List<Job> jobs;

	private final WriteGate writeGate;

	private final boolean enabled;

	private volatile boolean startupRoundFinished;

	JobRunner(List<Job> jobs, WriteGate writeGate, @Value("${app.jobs.enabled:true}") boolean enabled) {
		this.jobs = jobs.stream().sorted(Comparator.comparing(Job::stage)).toList();
		this.writeGate = writeGate;
		this.enabled = enabled;
	}

	/** Até isto ser verdadeiro, as escritas em {@code /api/**} respondem 503 (AD-17). */
	boolean startupRoundFinished() {
		return startupRoundFinished;
	}

	@EventListener(ApplicationReadyEvent.class)
	void runStartupRound() {
		try {
			if (enabled) {
				run(JobTrigger.STARTUP);
			}
		}
		finally {
			startupRoundFinished = true;
		}
	}

	@Scheduled(cron = "0 5 0 * * *", zone = "America/Sao_Paulo")
	void runDailyRound() {
		if (enabled) {
			run(JobTrigger.DAILY);
		}
	}

	/** Uma rodada, independentemente de {@code app.jobs.enabled}: é por aqui que os testes de job chamam. */
	void run(JobTrigger trigger) {
		try (WriteGate.Permit permit = writeGate.acquire()) {
			for (Job job : jobs) {
				try {
					job.run(trigger);
				}
				catch (Exception e) {
					log.error("Job {} falhou na rodada {}", AopProxyUtils.ultimateTargetClass(job).getName(), trigger, e);
				}
			}
		}
	}

}
