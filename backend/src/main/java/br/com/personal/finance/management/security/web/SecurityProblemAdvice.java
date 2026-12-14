package br.com.personal.finance.management.security.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * As exceções de segurança que nascem dentro do MVC, no {@code @PreAuthorize} (AD-15). Primeiro da ordem do
 * AD-7: sem isto, o {@code FallbackProblemAdvice} transformaria o 403 em 500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class SecurityProblemAdvice {

	@ExceptionHandler(AuthenticationException.class)
	ResponseEntity<ProblemDetail> unauthenticated() {
		return response(SecurityProblem.UNAUTHENTICATED);
	}

	@ExceptionHandler(AccessDeniedException.class)
	ResponseEntity<ProblemDetail> forbidden() {
		return response(SecurityProblem.FORBIDDEN);
	}

	private static ResponseEntity<ProblemDetail> response(SecurityProblem problem) {
		return ResponseEntity.status(problem.status()).body(problem.toProblemDetail());
	}

}
