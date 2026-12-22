package br.com.personal.finance.management.platform;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.RestController;

/** O slice web carrega a configuração do {@code platform} sem o {@code JobRunner}: ele precisa subir mesmo assim. */
@ActiveProfiles("test")
@WebMvcTest(controllers = PlatformWebSliceTest.Probe.class)
class PlatformWebSliceTest {

	@Test
	void aWebSliceStartsWithoutTheJobRunner() {
	}

	@RestController
	static class Probe {
	}

}
