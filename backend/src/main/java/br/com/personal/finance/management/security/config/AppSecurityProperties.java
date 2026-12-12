package br.com.personal.finance.management.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades {@code app.security.*} (AD-7, AD-10, AD-16). O bootstrap e o client secret são obrigatórios:
 * vazios, ou o bootstrap ainda com o valor de exemplo do {@code .env.example}, a aplicação não sobe.
 */
@ConfigurationProperties("app.security")
record AppSecurityProperties(String frontendUrl, String frontendOrigin, String bootstrapUsername, Keycloak keycloak) {

	static final String BOOTSTRAP_PLACEHOLDER = "change-me-username";

	AppSecurityProperties {
		require(frontendUrl, "app.security.frontend-url");
		require(frontendOrigin, "app.security.frontend-origin");
		require(bootstrapUsername, "app.security.bootstrap-username (APP_SECURITY_BOOTSTRAP_USERNAME no .env)");
		if (BOOTSTRAP_PLACEHOLDER.equalsIgnoreCase(bootstrapUsername.trim())) {
			throw new IllegalArgumentException(
					"APP_SECURITY_BOOTSTRAP_USERNAME ainda tem o valor de exemplo '" + BOOTSTRAP_PLACEHOLDER
							+ "': informe o username do Keycloak do primeiro usuário no .env");
		}
		if (keycloak == null) {
			throw new IllegalArgumentException("Defina app.security.keycloak.*");
		}
	}

	record Keycloak(String publicUrl, String internalUrl, String clientSecret) {

		Keycloak {
			require(publicUrl, "app.security.keycloak.public-url");
			require(internalUrl, "app.security.keycloak.internal-url");
			require(clientSecret, "app.security.keycloak.client-secret (KEYCLOAK_CLIENT_SECRET no .env)");
		}

		/** O {@code toString} gerado imprimiria o segredo em logs e mensagens de erro. */
		@Override
		public String toString() {
			return "Keycloak[publicUrl=" + publicUrl + ", internalUrl=" + internalUrl + ", clientSecret=***]";
		}

	}

	private static void require(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("Propriedade obrigatória sem valor: " + name);
		}
	}

}
