package br.com.personal.finance.management.platform;

import java.net.URI;

import jakarta.persistence.OptimisticLockException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Último advice da ordem do AD-7: os erros do próprio MVC mantêm o status, com texto genérico em português, e
 * qualquer exceção inesperada vira 500 {@code urn:pfm:erro-interno}. O detalhe técnico vai só para o log. Os
 * advices de módulo precisam declarar uma precedência maior que esta.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
class FallbackProblemAdvice extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(FallbackProblemAdvice.class);

	static final URI INTERNAL_ERROR = URI.create("urn:pfm:erro-interno");

	static final URI INVALID_REQUEST = URI.create("urn:pfm:validacao");

	static final URI CONFLICT = URI.create("urn:pfm:conflito");

	/** Bean Validation dos records de {@code web}: o AD-7 pede um erro por campo. */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "Confira os campos e tente de novo.");
		problem.setType(INVALID_REQUEST);
		problem.setTitle("Dados inválidos");
		problem.setProperty("errors",
				ex.getBindingResult()
					.getFieldErrors()
					.stream()
					.map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
					.toList());
		return super.handleExceptionInternal(ex, problem, headers, status, request);
	}

	/** Outra gravação chegou antes numa tabela versionada (AD-17). */
	@ExceptionHandler({ OptimisticLockingFailureException.class, OptimisticLockException.class })
	ResponseEntity<ProblemDetail> conflict(Exception e) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"Os dados mudaram; recarregue a tela.");
		problem.setType(CONFLICT);
		problem.setTitle("Dados mudaram");
		return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ProblemDetail> unexpected(Exception e) {
		log.error("Erro inesperado", e);
		return ResponseEntity.internalServerError().body(internalError());
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		Object actual = body == null && ex instanceof ErrorResponse error ? error.getBody() : body;
		if (status.is5xxServerError()) {
			log.error("Erro inesperado", ex);
		}
		if (hasOwnType(actual)) {
			return super.handleExceptionInternal(ex, actual, headers, status, request);
		}
		if (status.is5xxServerError()) {
			ProblemDetail problem = internalError();
			problem.setStatus(status.value());
			return super.handleExceptionInternal(ex, problem, headers, status, request);
		}
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "Não foi possível atender ao pedido.");
		problem.setTitle("Pedido recusado");
		return super.handleExceptionInternal(ex, problem, headers, status, request);
	}

	/** Um {@code ProblemDetail} com {@code type} próprio já foi escrito por quem lançou: não é substituído. */
	private static boolean hasOwnType(Object body) {
		return body instanceof ProblemDetail problem && problem.getType() != null
				&& !"about:blank".equals(problem.getType().toString());
	}

	private static ProblemDetail internalError() {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
				"Algo deu errado. Tente de novo.");
		problem.setType(INTERNAL_ERROR);
		problem.setTitle("Erro interno");
		return problem;
	}

	record FieldProblem(String field, String message) {
	}

}
