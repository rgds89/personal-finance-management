package br.com.personal.finance.management.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import br.com.personal.finance.management.platform.api.Job;
import br.com.personal.finance.management.platform.api.JobStage;
import br.com.personal.finance.management.platform.api.JobTrigger;
import br.com.personal.finance.management.platform.api.WriteGate;

/** Ordem, falha, desligamento e portão do executor de jobs (AD-10, AD-17), sem Spring. */
@ExtendWith(OutputCaptureExtension.class)
class JobRunnerTest {

	private final WriteGate gate = new SemaphoreWriteGate();

	private final List<String> ran = new ArrayList<>();

	@Test
	void theStartupRoundRunsInStageOrderHoldingTheGate() {
		Job payroll = job(JobStage.PAYROLL, trigger -> this.ran.add("payroll " + trigger));
		Job importing = job(JobStage.IMPORTING, trigger -> {
			assertThat(this.gate.tryAcquire()).isEmpty();
			this.ran.add("importing " + trigger);
		});
		Job planning = job(JobStage.PLANNING, trigger -> this.ran.add("planning " + trigger));
		JobRunner runner = new JobRunner(List.of(payroll, importing, planning), this.gate, true);
		assertThat(runner.startupRoundFinished()).isFalse();

		runner.runStartupRound();

		assertThat(this.ran).containsExactly("importing STARTUP", "planning STARTUP", "payroll STARTUP");
		assertThat(runner.startupRoundFinished()).isTrue();
		assertThat(this.gate.tryAcquire()).isPresent();
	}

	@Test
	void theDailyRoundUsesTheDailyTrigger() {
		JobRunner runner = new JobRunner(List.of(job(JobStage.PLANNING, trigger -> this.ran.add(trigger.name()))),
				this.gate, true);

		runner.runDailyRound();

		assertThat(this.ran).containsExactly("DAILY");
	}

	@Test
	void aFailingJobIsLoggedAndTheOthersStillRun(CapturedOutput output) {
		Job failing = job(JobStage.IMPORTING, trigger -> {
			throw new IllegalStateException("quebrou-de-proposito");
		});
		Job next = job(JobStage.PLANNING, trigger -> this.ran.add("planning"));
		JobRunner runner = new JobRunner(List.of(failing, next), this.gate, true);

		runner.runStartupRound();

		assertThat(this.ran).containsExactly("planning");
		assertThat(runner.startupRoundFinished()).isTrue();
		assertThat(this.gate.tryAcquire()).isPresent();
		assertThat(output).contains("falhou na rodada STARTUP").contains("quebrou-de-proposito");
	}

	@Test
	void disabledJobsNeverRunOnTheirOwnAndWritesAreReleased() {
		JobRunner runner = new JobRunner(List.of(job(JobStage.PLANNING, trigger -> this.ran.add("planning"))),
				this.gate, false);

		runner.runStartupRound();
		runner.runDailyRound();

		assertThat(this.ran).isEmpty();
		assertThat(runner.startupRoundFinished()).isTrue();
		runner.run(JobTrigger.DAILY);
		assertThat(this.ran).containsExactly("planning");
	}

	@Test
	void theRoundWaitsForAnOccupiedGate() throws Exception {
		JobRunner runner = new JobRunner(List.of(job(JobStage.PLANNING, trigger -> this.ran.add("planning"))),
				this.gate, true);
		WriteGate.Permit importing = this.gate.acquire();
		CompletableFuture<Void> round = CompletableFuture.runAsync(runner::runStartupRound);

		Thread.sleep(100);
		assertThat(round).isNotDone();
		assertThat(this.ran).isEmpty();
		assertThat(runner.startupRoundFinished()).isFalse();

		importing.close();
		round.get(5, TimeUnit.SECONDS);
		assertThat(this.ran).containsExactly("planning");
	}

	private static Job job(JobStage stage, Consumer<JobTrigger> action) {
		return new Job() {
			@Override
			public JobStage stage() {
				return stage;
			}

			@Override
			public void run(JobTrigger trigger) {
				action.accept(trigger);
			}
		};
	}

}
