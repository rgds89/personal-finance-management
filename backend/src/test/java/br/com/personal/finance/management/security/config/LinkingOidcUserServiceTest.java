package br.com.personal.finance.management.security.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import br.com.personal.finance.management.FixedClockConfiguration;
import br.com.personal.finance.management.TestcontainersConfiguration;
import br.com.personal.finance.management.security.application.IdentityLinkService;
import br.com.personal.finance.management.security.identity.AppOidcUser;
import br.com.personal.finance.management.security.identity.AppUserRepository;
import br.com.personal.finance.management.security.identity.LinkedUser;
import br.com.personal.finance.management.security.identity.LoginRejectedException;
import br.com.personal.finance.management.security.identity.UserLoginRepository;

/** O {@code OidcUserService} do callback: vincula com o issuer configurado, nunca o do token. */
@SpringBootTest
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, FixedClockConfiguration.class })
@Transactional
class LinkingOidcUserServiceTest {

	private static final String CONFIGURED_ISSUER = "http://localhost:8180/realms/finance";

	@Autowired
	IdentityLinkService linkService;

	@Autowired
	UserLoginRepository logins;

	@Autowired
	AppUserRepository users;

	@Test
	void bootstrapLoginReturnsPrincipalWithAppUserAndStoresTheConfiguredIssuer() {
		LinkingOidcUserService service = new LinkingOidcUserService(linkService, CONFIGURED_ISSUER, "roger-test");

		OidcUser principal = service.loadUser(request("http://token-says-another-issuer/realms/x", "sub-7", "roger-test"));

		assertThat(principal).isInstanceOf(AppOidcUser.class);
		LinkedUser linked = ((AppOidcUser) principal).linkedUser();
		assertThat(linked.username()).isEqualTo("roger-test");
		assertThat(users.findById(linked.appUserId())).isPresent();
		assertThat(logins.findByIssuerAndSubject(CONFIGURED_ISSUER, "sub-7")).isPresent();
		assertThat(logins.findByIssuerAndSubject("http://token-says-another-issuer/realms/x", "sub-7")).isEmpty();
	}

	@Test
	void failureOfTheLinkPropagatesSoNoAuthenticatedSessionIsCreated() {
		LinkingOidcUserService service = new LinkingOidcUserService(linkService, CONFIGURED_ISSUER, "roger-test");

		assertThatThrownBy(() -> service.loadUser(request(CONFIGURED_ISSUER, "sub-8", "outra-pessoa")))
			.isInstanceOf(LoginRejectedException.class);
		assertThat(users.count()).isZero();
	}

	private static OidcUserRequest request(String tokenIssuer, String subject, String username) {
		ClientRegistration registration = ClientRegistration.withRegistrationId("keycloak")
			.clientId("finance-bff")
			.clientSecret("x")
			.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
			.redirectUri("http://localhost:8383/login/oauth2/code/keycloak")
			.scope("openid", "profile")
			.authorizationUri("http://localhost:8180/auth")
			.tokenUri("http://localhost:8180/token")
			.jwkSetUri("http://localhost:8180/certs")
			.userNameAttributeName("preferred_username")
			.build();
		Instant now = Instant.now();
		OidcIdToken idToken = new OidcIdToken("id-token", now, now.plusSeconds(300),
				Map.of("iss", tokenIssuer, "sub", subject, "preferred_username", username));
		OAuth2AccessToken accessToken = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access", now,
				now.plusSeconds(300), Set.of("openid"));
		return new OidcUserRequest(registration, accessToken, idToken);
	}

}
