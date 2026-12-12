package br.com.personal.finance.management.security.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

/** Primeira chamada do Flutter: quem está logado. A autorização do caminho está na filter chain. */
@RestController
class MeController {

	@GetMapping("/api/me")
	MeResponse me(@AuthenticationPrincipal AppOidcUser principal) {
		LinkedUser user = principal.linkedUser();
		return new MeResponse(user.appUserId(), user.username(), user.memberId(), null);
	}

}
