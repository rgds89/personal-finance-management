package br.com.personal.finance.management.security.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Parameter;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.personal.finance.management.security.api.CurrentUser;
import br.com.personal.finance.management.security.api.CurrentUserProvider;

/** Primeira chamada do Flutter: quem está logado, o que pode e o token CSRF das escritas (AD-9). */
@RestController
class MeController {

	private final CurrentUserProvider currentUsers;

	MeController(CurrentUserProvider currentUsers) {
		this.currentUsers = currentUsers;
	}

	@GetMapping("/api/me")
	@PreAuthorize("isAuthenticated()")
	MeResponse me(@Parameter(hidden = true) CsrfToken csrfToken) {
		CurrentUser user = this.currentUsers.currentUser().orElseThrow();
		// Na ordem do catálogo, para a resposta ser estável; getToken() grava o token na sessão.
		return new MeResponse(user.appUserId(), user.username(), user.memberId(), null,
				user.permissions().stream().sorted().toList(), csrfToken.getToken());
	}

}
