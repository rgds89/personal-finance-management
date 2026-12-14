package br.com.personal.finance.management.security.web;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;

/**
 * Entry point e access denied handler da filter chain (AD-6, AD-15): a API nunca redireciona. O
 * {@code CsrfFilter} roda antes da autorização e chama o handler direto, então quem não tem sessão recebe 401,
 * não {@code csrf-invalido}: é o caso da sessão expirada.
 */
public class SecurityProblemHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
			throws IOException {
		write(response, SecurityProblem.UNAUTHENTICATED);
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
			throws IOException {
		if (!authenticated()) {
			write(response, SecurityProblem.UNAUTHENTICATED);
		}
		else if (exception instanceof CsrfException) {
			write(response, SecurityProblem.INVALID_CSRF);
		}
		else {
			write(response, SecurityProblem.FORBIDDEN);
		}
	}

	private static boolean authenticated() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication != null && authentication.isAuthenticated()
				&& !(authentication instanceof AnonymousAuthenticationToken);
	}

	private static void write(HttpServletResponse response, SecurityProblem problem) throws IOException {
		response.setStatus(problem.status().value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		response.getWriter().write(problem.toJson());
	}

}
