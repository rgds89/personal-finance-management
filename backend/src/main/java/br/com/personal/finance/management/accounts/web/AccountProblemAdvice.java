package br.com.personal.finance.management.accounts.web;

import java.net.URI;

import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.com.personal.finance.management.accounts.application.AccountRejectedException;

/** As recusas do cadastro de contas (AD-7 do sistema). Vem antes do {@code FallbackProblemAdvice}. */
@RestControllerAdvice
@Order(0)
class AccountProblemAdvice {

	private static final String TYPE_PREFIX = "urn:pfm:accounts:";

	@ExceptionHandler(AccountRejectedException.class)
	ResponseEntity<ProblemDetail> rejected(AccountRejectedException rejection) {
		return switch (rejection.reason()) {
			case NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "conta-nao-encontrada", "Conta não encontrada", rejection);
			case NAME_TAKEN -> problem(HttpStatus.CONFLICT, "nome-repetido", "Nome repetido", rejection);
			case TYPE_CHANGE -> refused("tipo-nao-muda", "Tipo da conta", rejection);
			case FORMAT_OF_ANOTHER_TYPE -> refused("formato-de-outro-tipo", "Formato de importação", rejection);
			case FILE_TYPE_REPEATED -> refused("formato-repetido", "Formato de importação", rejection);
			case CARD_ONLY_FIELD -> refused("campo-so-de-cartao", "Campo de cartão", rejection);
			case RESERVE_OUTSIDE_INVESTMENT -> refused("reserva-so-em-aplicacao", "Reserva de emergência", rejection);
			case REFERENCE_ON_CARD -> refused("agencia-conta-em-cartao", "Agência e conta", rejection);
			case MEMBER_NOT_FOUND -> refused("membro-nao-encontrado", "Membro não encontrado", rejection);
			case PAYMENT_ACCOUNT_NOT_FOUND ->
				refused("conta-pagadora-nao-encontrada", "Conta pagadora", rejection);
			case PAYMENT_ACCOUNT_NOT_CHECKING -> refused("conta-pagadora-nao-corrente", "Conta pagadora", rejection);
			case CARD_DIGITS_REPEATED -> refused("final-repetido", "Final repetido", rejection);
			case CARD_NOT_FOUND -> refused("cartao-nao-encontrado", "Cartão não encontrado", rejection);
			case GUARD_REFUSED -> refused("mudanca-recusada", "Mudança recusada", rejection);
			case OPENING_BALANCE_WITHOUT_DATE -> refused("saldo-sem-data", "Saldo inicial", rejection);
		};
	}

	private static ResponseEntity<ProblemDetail> refused(String reason, String title,
			AccountRejectedException rejection) {
		return problem(HttpStatus.UNPROCESSABLE_CONTENT, reason, title, rejection);
	}

	private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String reason, String title,
			AccountRejectedException rejection) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, rejection.getMessage());
		problem.setType(URI.create(TYPE_PREFIX + reason));
		problem.setTitle(title);
		return ResponseEntity.status(status).body(problem);
	}

}
