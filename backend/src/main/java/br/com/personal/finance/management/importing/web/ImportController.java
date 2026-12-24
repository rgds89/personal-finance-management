package br.com.personal.finance.management.importing.web;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import br.com.personal.finance.management.importing.application.ImportService;

/** O envio de um extrato ou fatura. A senha vem no corpo, nunca na URL (AD-11 de importação). */
@RestController
@RequestMapping("/api/imports")
class ImportController {

	private final ImportService imports;

	ImportController(ImportService imports) {
		this.imports = imports;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize("hasAuthority('import:write')")
	void upload(@RequestParam Long accountId, @RequestParam MultipartFile file,
			@RequestParam(required = false) String password) throws IOException {
		String name = file.getOriginalFilename();
		this.imports.importFile(accountId, name == null || name.isBlank() ? "arquivo" : name, file.getBytes(),
				password);
	}

}
