package br.com.personal.finance.management.importing.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import br.com.personal.finance.management.importing.application.ImportRejectedException;

/** Todo erro da importação sai no formato dela (AD-20 de importação), antes dos advices de domínio. */
@RestControllerAdvice(assignableTypes = ImportController.class)
@Order(-10)
class ImportProblemAdvice {

	private static final Logger log = LoggerFactory.getLogger(ImportProblemAdvice.class);

	@ExceptionHandler(ImportRejectedException.class)
	ResponseEntity<ImportResponse> rejected(ImportRejectedException rejection) {
		HttpStatus status = switch (rejection.kind()) {
			case REFUSED -> HttpStatus.UNPROCESSABLE_CONTENT;
			case BUSY -> HttpStatus.CONFLICT;
			case NOT_RECORDED -> HttpStatus.INTERNAL_SERVER_ERROR;
		};
		return ResponseEntity.status(status)
			.body(ImportResponse.refused(rejection.batchId(), rejection.getMessage()));
	}

	@ExceptionHandler({ MissingServletRequestParameterException.class, MissingServletRequestPartException.class,
			MethodArgumentTypeMismatchException.class })
	ResponseEntity<ImportResponse> incomplete(Exception e) {
		return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
			.body(ImportResponse.refused(null, "Escolha a conta e o arquivo."));
	}

	/** O {@code AccessDeniedException} não chega aqui: o advice de segurança vem antes. */
	@ExceptionHandler(Exception.class)
	ResponseEntity<ImportResponse> unexpected(Exception e) {
		log.error("Erro inesperado na importação", e);
		return ResponseEntity.internalServerError()
			.body(ImportResponse.refused(null, "Algo deu errado. Tente de novo."));
	}

}
