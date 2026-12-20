package br.com.personal.finance.management.household.web;

import java.net.URI;

import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.com.personal.finance.management.household.application.MemberRejectedException;

/** As recusas do cadastro de membros (AD-7 do sistema). Vem antes do {@code FallbackProblemAdvice}. */
@RestControllerAdvice
@Order(0)
class MemberProblemAdvice {

	private static final String TYPE_PREFIX = "urn:pfm:household:";

	@ExceptionHandler(MemberRejectedException.class)
	ResponseEntity<ProblemDetail> rejected(MemberRejectedException rejection) {
		return switch (rejection.reason()) {
			case NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "membro-nao-encontrado", "Membro não encontrado", rejection);
			case NAME_TAKEN -> problem(HttpStatus.CONFLICT, "nome-repetido", "Nome repetido", rejection);
			case LOGIN_OF_ANOTHER_MEMBER ->
				problem(HttpStatus.UNPROCESSABLE_CONTENT, "login-de-outro-membro", "Login de outro membro", rejection);
			case LOGIN_NOT_FOR_HOUSEHOLD ->
				problem(HttpStatus.UNPROCESSABLE_CONTENT, "login-em-membro-casa", "Membro sem login", rejection);
			case LOGIN_LOCKED ->
				problem(HttpStatus.UNPROCESSABLE_CONTENT, "login-nao-pode-mudar", "Login já usado", rejection);
			case OWN_LOGIN -> problem(HttpStatus.UNPROCESSABLE_CONTENT, "proprio-login", "O seu login", rejection);
		};
	}

	private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String reason, String title,
			MemberRejectedException rejection) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, rejection.getMessage());
		problem.setType(URI.create(TYPE_PREFIX + reason));
		problem.setTitle(title);
		return ResponseEntity.status(status).body(problem);
	}

}
