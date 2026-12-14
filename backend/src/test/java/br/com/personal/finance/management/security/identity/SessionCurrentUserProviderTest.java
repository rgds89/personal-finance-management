package br.com.personal.finance.management.security.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;

import br.com.personal.finance.management.security.api.CurrentUser;
import br.com.personal.finance.management.security.api.Permission;

class SessionCurrentUserProviderTest {

	private final SessionCurrentUserProvider provider = new SessionCurrentUserProvider();

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void theLinkedUserAndItsPermissionsComeFromTheSession() {
		List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("account:read"),
				new SimpleGrantedAuthority("SCOPE_openid"));
		Instant now = Instant.parse("2026-12-13T12:00:00Z");
		OidcIdToken token = new OidcIdToken("t", now, now.plusSeconds(60), Map.of("sub", "sub-1", "preferred_username", "roger-test"));
		AppOidcUser principal = new AppOidcUser(authorities, token, null, new LinkedUser(7L, "roger-test", 3L));
		SecurityContextHolder.getContext()
			.setAuthentication(new OAuth2AuthenticationToken(principal, authorities, "keycloak"));

		assertThat(this.provider.currentUser())
			.contains(new CurrentUser(7L, "roger-test", 3L, Set.of(Permission.ACCOUNT_READ)));
	}

	@Test
	void thereIsNoUserWithoutAnAuthenticatedRequest() {
		assertThat(this.provider.currentUser()).isEmpty();

		SecurityContextHolder.getContext()
			.setAuthentication(new AnonymousAuthenticationToken("key", "anonymousUser",
					List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

		assertThat(this.provider.currentUser()).isEmpty();
	}

}
