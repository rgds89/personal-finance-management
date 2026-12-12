package br.com.personal.finance.management.security.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

/** Propriedades obrigatórias (AD-4, AD-16) e o {@code ClientRegistration} em código (AD-7). */
class AppSecurityPropertiesTest {

	private static AppSecurityProperties props(String bootstrap, String secret) {
		return new AppSecurityProperties("http://localhost:3000", "http://localhost:3000", bootstrap,
				new AppSecurityProperties.Keycloak("http://localhost:8180", "http://keycloak:8080", secret));
	}

	@Test
	void blankBootstrapUsernameStopsStartup() {
		assertThatThrownBy(() -> props(" ", "segredo")).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("APP_SECURITY_BOOTSTRAP_USERNAME");
		assertThatThrownBy(() -> props(null, "segredo")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void examplePlaceholderStopsStartup() {
		assertThatThrownBy(() -> props("change-me-username", "segredo")).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("change-me-username");
	}

	@Test
	void examplePlaceholderStopsStartupWhateverTheCaseOrSpaces() {
		assertThatThrownBy(() -> props("  Change-Me-Username ", "segredo")).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("change-me-username");
	}

	@Test
	void toStringNeverPrintsTheClientSecret() {
		AppSecurityProperties props = props("roger", "segredo-super-secreto");

		assertThat(props.toString()).doesNotContain("segredo-super-secreto");
		assertThat(props.keycloak().toString()).doesNotContain("segredo-super-secreto").contains("clientSecret=***");
	}

	@Test
	void blankClientSecretStopsStartup() {
		assertThatThrownBy(() -> props("roger", "")).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("KEYCLOAK_CLIENT_SECRET");
	}

	@Test
	void registrationUsesPublicIssuerAndAuthorizationUriAndInternalTokenAndJwks() {
		AppSecurityProperties props = props("roger", "segredo");

		ClientRegistration reg = ClientRegistrationConfiguration.registration(props, "http://localhost:8383");

		String oidc = "/realms/finance/protocol/openid-connect";
		assertThat(reg.getRegistrationId()).isEqualTo("keycloak");
		assertThat(reg.getClientId()).isEqualTo("finance-bff");
		assertThat(reg.getAuthorizationGrantType()).isEqualTo(AuthorizationGrantType.AUTHORIZATION_CODE);
		assertThat(reg.getRedirectUri()).isEqualTo("http://localhost:8383/login/oauth2/code/keycloak");
		assertThat(reg.getScopes()).containsExactlyInAnyOrder("openid", "profile");
		assertThat(reg.getProviderDetails().getIssuerUri()).isEqualTo("http://localhost:8180/realms/finance");
		assertThat(reg.getProviderDetails().getAuthorizationUri()).isEqualTo("http://localhost:8180" + oidc + "/auth");
		assertThat(reg.getProviderDetails().getTokenUri()).isEqualTo("http://keycloak:8080" + oidc + "/token");
		assertThat(reg.getProviderDetails().getJwkSetUri()).isEqualTo("http://keycloak:8080" + oidc + "/certs");
		assertThat(reg.getProviderDetails().getUserInfoEndpoint().getUri()).isNull();
		assertThat(reg.getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName())
			.isEqualTo("preferred_username");
		assertThat(ClientRegistrationConfiguration.issuer(props)).isEqualTo("http://localhost:8180/realms/finance");
	}

}
