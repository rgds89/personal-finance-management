package br.com.personal.finance.management.security.web;

import java.util.List;
import java.util.Optional;

import io.swagger.v3.oas.annotations.Parameter;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.personal.finance.management.security.api.CurrentUser;
import br.com.personal.finance.management.security.api.CurrentUserProvider;
import br.com.personal.finance.management.security.api.DirectoryMember;
import br.com.personal.finance.management.security.application.CurrentMemberService;

/** Primeira chamada do Flutter: quem está logado, o que pode e o token CSRF das escritas (AD-9). */
@RestController
class MeController {

	private final CurrentUserProvider currentUsers;

	private final CurrentMemberService members;

	MeController(CurrentUserProvider currentUsers, CurrentMemberService members) {
		this.currentUsers = currentUsers;
		this.members = members;
	}

	@GetMapping("/api/me")
	@PreAuthorize("isAuthenticated()")
	MeResponse me(@Parameter(hidden = true) CsrfToken csrfToken) {
		CurrentUser user = this.currentUsers.currentUser().orElseThrow();
		Optional<DirectoryMember> member = this.members.memberOf(user.appUserId());
		// Na ordem do catálogo, para a resposta ser estável; getToken() grava o token na sessão.
		return new MeResponse(user.appUserId(), user.username(), member.map(DirectoryMember::id).orElse(null),
				member.map(DirectoryMember::name).orElse(null),
				user.permissions().stream().sorted().toList(), csrfToken.getToken());
	}

}
