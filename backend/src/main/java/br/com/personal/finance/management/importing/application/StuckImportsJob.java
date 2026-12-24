package br.com.personal.finance.management.importing.application;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.personal.finance.management.importing.persist.ImportBatchRepository;
import br.com.personal.finance.management.importing.persist.ImportStatus;
import br.com.personal.finance.management.platform.api.Job;
import br.com.personal.finance.management.platform.api.JobStage;
import br.com.personal.finance.management.platform.api.JobTrigger;

/** Na subida, a tentativa que ficou presa em {@code PROCESSING} vira {@code FAILED} (AD-20 de importação). */
@Component
class StuckImportsJob implements Job {

	private final ImportBatchRepository batches;

	private final Clock clock;

	StuckImportsJob(ImportBatchRepository batches, Clock clock) {
		this.batches = batches;
		this.clock = clock;
	}

	@Override
	public JobStage stage() {
		return JobStage.IMPORTING;
	}

	@Override
	@Transactional
	public void run(JobTrigger trigger) {
		if (trigger != JobTrigger.STARTUP) {
			return;
		}
		LocalDateTime now = LocalDateTime.now(this.clock);
		this.batches.findByStatusAndStartedAtBefore(ImportStatus.PROCESSING, now.minus(ImportService.STUCK_AFTER))
			.forEach(batch -> batch.fail("importação interrompida", 0, now));
	}

}
