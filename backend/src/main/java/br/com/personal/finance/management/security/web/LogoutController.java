package br.com.personal.finance.management.security.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Logout do app (AD-12): encerra a sessão do Keycloak por back-channel, invalida a sessão, apaga o cookie e
 * responde 204. O CSRF vale como em qualquer escrita. Falha no Keycloak é aviso e não impede o logout local.
 */
@RestController
class LogoutController {

	private static final Logger log = LoggerFactory.getLogger(LogoutController.class);

	/** Mesmo registro do {@code ClientRegistrationConfiguration}. */
	private static final String REGISTRATION_ID = "keycloak";

	private final OAuth2AuthorizedClientRepository authorizedClients;

	private final RemoteSessionEnder remoteSession;

	LogoutController(OAuth2AuthorizedClientRepository authorizedClients, RemoteSessionEnder remoteSession) {
		this.authorizedClients = authorizedClients;
		this.remoteSession = remoteSession;
	}

	@PostMapping("/api/logout")
	@PreAuthorize("isAuthenticated()")
	ResponseEntity<Void> logout(Authentication authentication, HttpServletRequest request) {
		endRemoteSession(authentication, request);
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
		SecurityContextHolder.clearContext();
		return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, expiredSessionCookie(request).toString()).build();
	}

	private void endRemoteSession(Authentication authentication, HttpServletRequest request) {
		OAuth2AuthorizedClient client = this.authorizedClients.loadAuthorizedClient(REGISTRATION_ID, authentication,
				request);
		if (client == null || client.getRefreshToken() == null) {
			log.warn("Logout sem refresh token na sessão: a sessão do Keycloak não foi encerrada");
			return;
		}
		try {
			this.remoteSession.end(client.getRefreshToken().getTokenValue());
		}
		catch (RuntimeException ex) {
			// Sem a exceção no log: a mensagem do cliente HTTP pode trazer o corpo da resposta.
			log.warn("Não foi possível encerrar a sessão no Keycloak ({}); o logout local segue",
					ex.getClass().getSimpleName());
		}
	}

	/**
	 * Expira o cookie com os atributos que o servidor aplicou ao da sessão (application.yaml, AD-5): nome, path,
	 * domain, Secure e SameSite vêm da configuração do contêiner, para o navegador reconhecer o mesmo cookie quando
	 * entrar TLS (AD-13). HttpOnly é sempre ligado e o SameSite cai em Lax quando o contêiner não o informa.
	 */
	private static ResponseCookie expiredSessionCookie(HttpServletRequest request) {
		var config = request.getServletContext().getSessionCookieConfig();
		String sameSite = config.getAttribute("SameSite");
		return ResponseCookie.from(config.getName() == null ? "JSESSIONID" : config.getName(), "")
			.maxAge(0)
			.path(config.getPath() == null ? "/" : config.getPath())
			.domain(config.getDomain())
			.secure(config.isSecure())
			.httpOnly(true)
			.sameSite(sameSite == null ? "Lax" : sameSite)
			.build();
	}

}
