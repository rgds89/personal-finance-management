package br.com.personal.finance.management.security.web;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/**
 * Os três erros de segurança e seus textos (AD-15). O Flutter decide a ação pelo {@code type}; o {@code detail}
 * não diz qual permissão faltou nem se o usuário existe.
 */
enum SecurityProblem {

	UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "urn:pfm:auth:nao-autenticado", "Não autenticado",
			"Entre para continuar."),
	FORBIDDEN(HttpStatus.FORBIDDEN, "urn:pfm:auth:sem-permissao", "Sem permissão",
			"Você não tem acesso a esta área."),
	INVALID_CSRF(HttpStatus.FORBIDDEN, "urn:pfm:auth:csrf-invalido", "Requisição não confirmada",
			"Não foi possível confirmar o pedido. Tente de novo.");

	private final HttpStatus status;

	private final String type;

	private final String title;

	private final String detail;

	SecurityProblem(HttpStatus status, String type, String title, String detail) {
		this.status = status;
		this.type = type;
		this.title = title;
		this.detail = detail;
	}

	HttpStatus status() {
		return this.status;
	}

	ProblemDetail toProblemDetail() {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(this.status, this.detail);
		problem.setType(URI.create(this.type));
		problem.setTitle(this.title);
		return problem;
	}

	/** Para a filter chain, que responde antes do MVC. Os textos são constantes sem aspas nem barras. */
	String toJson() {
		return "{\"type\":\"%s\",\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\"}".formatted(this.type, this.title,
				this.status.value(), this.detail);
	}

}
