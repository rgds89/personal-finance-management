package br.com.personal.finance.management.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.support.SimpleTriggerContext;
import org.springframework.test.context.ActiveProfiles;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.platform.api.Job;
import br.com.personal.finance.management.platform.api.JobStage;
import br.com.personal.finance.management.platform.api.JobTrigger;

/** O que só o contexto Spring prova: a rodada diária está agendada e {@code app.jobs.enabled} é lido (AD-10). */
@SpringBootTest
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, JobSchedulingTest.Counting.class })
class JobSchedulingTest {

	@Autowired
	List<ScheduledTaskHolder> holders;

	@Autowired
	CountingJob job;

	@Test
	void theDailyRoundIsScheduledForFiveAfterMidnightInSaoPaulo() {
		List<CronTask> daily = this.holders.stream()
			.flatMap(holder -> holder.getScheduledTasks().stream())
			.map(ScheduledTask::getTask)
			.filter(CronTask.class::isInstance)
			.map(CronTask.class::cast)
			.filter(task -> task.toString().endsWith("JobRunner.runDailyRound"))
			.toList();

		assertThat(daily).hasSize(1);
		Clock noonUtc = Clock.fixed(Instant.parse("2026-12-12T12:00:00Z"), ZoneOffset.UTC);
		assertThat(daily.getFirst().getTrigger().nextExecution(new SimpleTriggerContext(noonUtc)))
			.isEqualTo(Instant.parse("2026-12-13T03:05:00Z"));
	}

	@Test
	void theTestProfileKeepsTheJobsOff() {
		assertThat(this.job.rounds).hasValue(0);
	}

	@Test
	void theApplicationKeepsTheJobsOnByDefault() throws IOException {
		Object enabled = new YamlPropertySourceLoader()
			.load("application", new ClassPathResource("application.yaml"))
			.getFirst()
			.getProperty("app.jobs.enabled");

		assertThat(enabled).isEqualTo(true);
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Counting {

		@Bean
		CountingJob countingJob() {
			return new CountingJob();
		}

	}

	static class CountingJob implements Job {

		final AtomicInteger rounds = new AtomicInteger();

		@Override
		public JobStage stage() {
			return JobStage.PLANNING;
		}

		@Override
		public void run(JobTrigger trigger) {
			this.rounds.incrementAndGet();
		}

	}

}
