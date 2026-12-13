package br.com.personal.finance.management.security.config;

import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import br.com.personal.finance.management.security.application.IdentityLinkService;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.LinkedUser;

/**
 * {@code OidcUserService} do callback do login (AD-4): vincula o login ao {@code app_user} antes de a sessão
 * autenticada existir. O {@code issuer} usado é o configurado (AD-7), nunca o lido do token.
 */
class LinkingOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

	private final OAuth2UserService<OidcUserRequest, OidcUser> delegate;

	private final IdentityLinkService linkService;

	private final String issuer;

	private final String bootstrapUsername;

	LinkingOidcUserService(IdentityLinkService linkService, String issuer, String bootstrapUsername) {
		this(new OidcUserService(), linkService, issuer, bootstrapUsername);
	}

	LinkingOidcUserService(OAuth2UserService<OidcUserRequest, OidcUser> delegate, IdentityLinkService linkService,
			String issuer, String bootstrapUsername) {
		this.delegate = delegate;
		this.linkService = linkService;
		this.issuer = issuer;
		this.bootstrapUsername = bootstrapUsername;
	}

	@Override
	public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
		OidcUser oidcUser = delegate.loadUser(request);
		LinkedUser linked = linkService.link(issuer, oidcUser.getSubject(), oidcUser.getPreferredUsername(),
				bootstrapUsername);
		return new AppOidcUser(oidcUser.getAuthorities(), oidcUser.getIdToken(), oidcUser.getUserInfo(), linked);
	}

}
