package br.com.personal.finance.management.security.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

/**
 * {@code ClientRegistration} em código (AD-7): sem {@code issuer-uri} nem descoberta em propriedades.
 * O {@code issuerUri} é o público, para o Spring conferir o {@code iss}; a autorização usa a URL pública
 * (o navegador abre) e token e JWKS usam a interna (o backend chama).
 */
@Configuration(proxyBeanMethods = false)
class ClientRegistrationConfiguration {

	static final String REGISTRATION_ID = "keycloak";

	static final String REALM = "finance";

	static final String CLIENT_ID = "finance-bff";

	private static final String OIDC = "/realms/" + REALM + "/protocol/openid-connect";

	@Bean
	ClientRegistrationRepository clientRegistrationRepository(AppSecurityProperties props,
			@Value("${app.backend-url}") String backendUrl) {
		return new InMemoryClientRegistrationRepository(registration(props, backendUrl));
	}

	/** O issuer conferido e gravado em {@code user_login}: o público, nunca o lido do token. */
	static String issuer(AppSecurityProperties props) {
		return props.keycloak().publicUrl() + "/realms/" + REALM;
	}

	/** O endpoint de logout do realm, pela URL interna: o backend chama, o navegador nunca (AD-12). */
	static String logoutUri(AppSecurityProperties props) {
		return props.keycloak().internalUrl() + OIDC + "/logout";
	}

	static ClientRegistration registration(AppSecurityProperties props, String backendUrl) {
		AppSecurityProperties.Keycloak kc = props.keycloak();
		return ClientRegistration.withRegistrationId(REGISTRATION_ID)
			.clientId(CLIENT_ID)
			.clientSecret(kc.clientSecret())
			.clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
			.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
			.redirectUri(backendUrl + "/login/oauth2/code/" + REGISTRATION_ID)
			.scope("openid", "profile")
			.issuerUri(issuer(props))
			.authorizationUri(kc.publicUrl() + OIDC + "/auth")
			.tokenUri(kc.internalUrl() + OIDC + "/token")
			.jwkSetUri(kc.internalUrl() + OIDC + "/certs")
			.userNameAttributeName("preferred_username")
			.clientName("Keycloak")
			.build();
	}

}
