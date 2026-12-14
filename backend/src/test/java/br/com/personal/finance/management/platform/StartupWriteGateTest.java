package br.com.personal.finance.management.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.json.JsonMapper;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.platform.api.Job;
import br.com.personal.finance.management.platform.api.JobStage;
import br.com.personal.finance.management.platform.api.JobTrigger;

/**
 * O bloqueio de escrita na subida (AD-17), na ordem real: um job faz as requisições de dentro da rodada de
 * subida, com os jobs ligados e a filter chain de produção; depois que a aplicação sobe, a mesma escrita passa.
 */
@SpringBootTest(properties = "app.jobs.enabled=true")
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, StartupWriteGateTest.SlowStartup.class })
class StartupWriteGateTest {

	private static final String PATH = "/api/teste-subida";

	private static final List<HttpMethod> WRITES = List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH,
			HttpMethod.DELETE);

	@Autowired
	RequestingJob job;

	@Autowired
	WriteProbe probe;

	@Autowired
	ApplicationContext context;

	@Test
	void writesAnswer503UntilTheStartupRoundFinishes() throws Exception {
		assertThat(this.job.writes).hasSize(WRITES.size());
		for (MockHttpServletResponse response : this.job.writes) {
			assertThat(response.getStatus()).isEqualTo(503);
			assertThat(response.getContentType()).startsWith("application/problem+json");
			assertThat(JsonMapper.shared().readValue(response.getContentAsString(StandardCharsets.UTF_8), Map.class))
				.isEqualTo(Map.of("type", "urn:pfm:iniciando", "title", "App iniciando", "status", 503, "detail",
						"O app está terminando de iniciar; tente de novo em instantes."));
		}
		assertThat(this.job.writesExecutedDuringStartup).isZero();
		assertThat(this.job.read.getStatus()).isEqualTo(200);
		assertThat(this.job.anonymousWrite.getStatus()).isEqualTo(401);

		for (HttpMethod method : WRITES) {
			assertThat(perform(this.context, method).getStatus()).isEqualTo(200);
		}
		assertThat(this.probe.writes).hasValue(WRITES.size());
	}

	private static MockHttpServletResponse perform(ApplicationContext context, HttpMethod method) throws Exception {
		return mvc(context)
			.perform(MockMvcRequestBuilders.request(method, PATH).with(oidcLogin()).with(csrf().asHeader()))
			.andReturn()
			.getResponse();
	}

	private static MockMvc mvc(ApplicationContext context) {
		return MockMvcBuilders.webAppContextSetup((WebApplicationContext) context).apply(springSecurity()).build();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class SlowStartup {

		@Bean
		WriteProbe writeProbe() {
			return new WriteProbe();
		}

		@Bean
		RequestingJob requestingJob(ApplicationContext context, WriteProbe probe) {
			return new RequestingJob(context, probe);
		}

	}

	/** Um job que, enquanto a rodada ainda não terminou, faz requisições à própria aplicação. */
	static class RequestingJob implements Job {

		private final ApplicationContext context;

		private final WriteProbe probe;

		final List<MockHttpServletResponse> writes = new ArrayList<>();

		MockHttpServletResponse read;

		MockHttpServletResponse anonymousWrite;

		int writesExecutedDuringStartup;

		RequestingJob(ApplicationContext context, WriteProbe probe) {
			this.context = context;
			this.probe = probe;
		}

		@Override
		public JobStage stage() {
			return JobStage.IMPORTING;
		}

		@Override
		public void run(JobTrigger trigger) {
			try {
				for (HttpMethod method : WRITES) {
					this.writes.add(perform(this.context, method));
				}
				this.read = perform(this.context, HttpMethod.GET);
				this.anonymousWrite = mvc(this.context)
					.perform(MockMvcRequestBuilders.post(PATH).with(csrf().asHeader()))
					.andReturn()
					.getResponse();
				this.writesExecutedDuringStartup = this.probe.writes.get();
			}
			catch (Exception e) {
				throw new IllegalStateException(e);
			}
		}

	}

	@RestController
	static class WriteProbe {

		final AtomicInteger writes = new AtomicInteger();

		@RequestMapping(path = PATH, method = RequestMethod.GET)
		void read() {
		}

		@RequestMapping(path = PATH, method = { RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH,
				RequestMethod.DELETE })
		void write() {
			this.writes.incrementAndGet();
		}

	}

}
