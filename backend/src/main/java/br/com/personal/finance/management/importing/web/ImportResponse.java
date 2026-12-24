package br.com.personal.finance.management.importing.web;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/** A resposta de importação (AD-7 de importação), a mesma no aceite e em toda recusa. */
@JsonInclude(JsonInclude.Include.NON_NULL)
record ImportResponse(String status, Long batchId, List<Error> errors, List<Warning> warnings) {

	/** A recusa de nível 1: um motivo, sem local no arquivo. */
	static ImportResponse refused(Long batchId, String reason) {
		return new ImportResponse("FAILED", batchId,
				List.of(new Error(1, null, null, null, null, null, reason, null, null, null)), List.of());
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Error(int level, Integer page, Integer line, String section, String sectionTitle, String rawText,
			String reason, String expected, String actual, String difference) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Warning(String reason, Integer page, Integer line) {
	}

}
