package br.com.personal.finance.management.platform;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 503 {@code urn:pfm:iniciando} para toda escrita até o fim da rodada de subida (AD-17). Roda depois da filter
 * chain: sem sessão a resposta continua 401, e sem CSRF, 403.
 */
class StartupWriteInterceptor implements HandlerInterceptor {

	private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

	private final JobRunner jobRunner;

	StartupWriteInterceptor(JobRunner jobRunner) {
		this.jobRunner = jobRunner;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
			throws IOException {
		if (jobRunner.startupRoundFinished() || !WRITE_METHODS.contains(request.getMethod())) {
			return true;
		}
		response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		response.getWriter()
			.write("{\"type\":\"urn:pfm:iniciando\",\"title\":\"App iniciando\",\"status\":503,"
					+ "\"detail\":\"O app está terminando de iniciar; tente de novo em instantes.\"}");
		return false;
	}

}
