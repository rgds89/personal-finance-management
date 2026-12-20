package br.com.personal.finance.management.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import jakarta.persistence.OptimisticLockException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;

/** O último advice do AD-7, pela aplicação inteira. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class, FallbackProblemAdviceTest.Failing.class })
@ExtendWith(OutputCaptureExtension.class)
class FallbackProblemAdviceTest {

	@Autowired
	MockMvc mvc;

	@Test
	void anUnexpectedExceptionIsA500WithoutTechnicalDetail(CapturedOutput output) throws Exception {
		String body = this.mvc.perform(get("/api/teste-erro").with(oidcLogin()))
			.andExpect(status().isInternalServerError())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.type").value("urn:pfm:erro-interno"))
			.andExpect(jsonPath("$.detail").value("Algo deu errado. Tente de novo."))
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);

		assertThat(body).doesNotContain("tabela-secreta").doesNotContain("IllegalStateException");
		assertThat(output).contains("Erro inesperado").contains("tabela-secreta");
	}

	@Test
	void mvcErrorsKeepTheirStatusWithAGenericPortugueseText() throws Exception {
		assertRefused(this.mvc.perform(post("/api/teste-erro").with(oidcLogin()).with(csrf().asHeader()))
			.andExpect(status().isMethodNotAllowed()));
		assertRefused(this.mvc
			.perform(post("/api/teste-corpo").contentType(MediaType.APPLICATION_JSON)
				.content("{ilegivel")
				.with(oidcLogin())
				.with(csrf().asHeader()))
			.andExpect(status().isBadRequest()));
		assertRefused(this.mvc.perform(get("/api/rota-que-nao-existe").with(oidcLogin()))
			.andExpect(status().isNotFound()));
	}

	@Test
	void aProblemThatAlreadyHasItsOwnTypeIsNotReplaced() throws Exception {
		this.mvc.perform(get("/api/teste-proprio").with(oidcLogin()))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.type").value("urn:pfm:teste:motivo"))
			.andExpect(jsonPath("$.detail").value("Texto do módulo."));
	}

	@Test
	void aConcurrentWriteIsA409WhereverItIsDetected() throws Exception {
		for (String route : new String[] { "/api/teste-conflito", "/api/teste-conflito-jpa" }) {
			this.mvc.perform(get(route).with(oidcLogin()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.type").value("urn:pfm:conflito"))
				.andExpect(jsonPath("$.detail").value("Os dados mudaram; recarregue a tela."));
		}
	}

	@Test
	void anMvcServerErrorKeepsItsStatusInTheBodyToo(CapturedOutput output) throws Exception {
		this.mvc.perform(get("/api/teste-indisponivel").with(oidcLogin()))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.status").value(503))
			.andExpect(jsonPath("$.type").value("urn:pfm:erro-interno"))
			.andExpect(jsonPath("$.detail").value("Algo deu errado. Tente de novo."));

		assertThat(output).contains("Erro inesperado").contains("detalhe-interno");
	}

	@Test
	void aServerErrorWithItsOwnTypeIsLoggedToo(CapturedOutput output) throws Exception {
		this.mvc.perform(get("/api/teste-proprio-5xx").with(oidcLogin()))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.type").value("urn:pfm:teste:fora-do-ar"));

		assertThat(output).contains("Erro inesperado").contains("causa-interna");
	}

	@Test
	void withJobsDisabledWritesAreNotBlocked() throws Exception {
		this.mvc
			.perform(post("/api/teste-corpo").contentType(MediaType.APPLICATION_JSON)
				.content("{}")
				.with(oidcLogin())
				.with(csrf().asHeader()))
			.andExpect(status().isOk());
	}

	private static void assertRefused(ResultActions result) throws Exception {
		result.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.title").value("Pedido recusado"))
			.andExpect(jsonPath("$.detail").value("Não foi possível atender ao pedido."));
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Failing {

		@Bean
		FailingController failingController() {
			return new FailingController();
		}

	}

	@RestController
	static class FailingController {

		@GetMapping("/api/teste-erro")
		void fail() {
			throw new IllegalStateException("falha na tabela-secreta");
		}

		@GetMapping("/api/teste-conflito")
		void staleData() {
			throw new OptimisticLockingFailureException("versão velha");
		}

		@GetMapping("/api/teste-conflito-jpa")
		void staleEntity() {
			throw new OptimisticLockException("versão velha");
		}

		@GetMapping("/api/teste-proprio")
		void ownProblem() {
			ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Texto do módulo.");
			problem.setType(URI.create("urn:pfm:teste:motivo"));
			throw new ErrorResponseException(HttpStatus.CONFLICT, problem, null);
		}

		@GetMapping("/api/teste-indisponivel")
		void unavailable() {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "detalhe-interno");
		}

		@GetMapping("/api/teste-proprio-5xx")
		void ownServerProblem() {
			ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "Texto do módulo.");
			problem.setType(URI.create("urn:pfm:teste:fora-do-ar"));
			throw new ErrorResponseException(HttpStatus.BAD_GATEWAY, problem, new IllegalStateException("causa-interna"));
		}

		@PostMapping("/api/teste-corpo")
		void body(@RequestBody Map<String, String> body) {
		}

	}

}
