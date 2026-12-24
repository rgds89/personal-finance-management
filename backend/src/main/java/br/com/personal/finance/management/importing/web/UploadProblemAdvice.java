package br.com.personal.finance.management.importing.web;

import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/**
 * O multipart que falha (AD-7 do sistema). O {@code resolve-lazily} adia a leitura até os argumentos do método, já
 * com o handler escolhido, e por isso o advice vale só para o controller de importação.
 */
@RestControllerAdvice(assignableTypes = ImportController.class)
@Order(-20)
class UploadProblemAdvice {

	@ExceptionHandler(MultipartException.class)
	ResponseEntity<ImportResponse> multipart(MultipartException failure) {
		boolean tooLarge = failure instanceof MaxUploadSizeExceededException;
		return ResponseEntity.status(tooLarge ? HttpStatus.CONTENT_TOO_LARGE : HttpStatus.UNPROCESSABLE_CONTENT)
			.body(ImportResponse.refused(null,
					tooLarge ? "O arquivo passa de 20 MB." : "Não foi possível receber o arquivo. Envie de novo."));
	}

}
