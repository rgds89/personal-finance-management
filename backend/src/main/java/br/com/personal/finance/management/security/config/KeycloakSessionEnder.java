package br.com.personal.finance.management.security.config;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import br.com.personal.finance.management.security.web.RemoteSessionEnder;

/**
 * POST no endpoint de logout do realm com o {@code refresh_token} da sessão e a autenticação do client (AD-12).
 * Não usa o logout iniciado pelo navegador: sem redirect e sem ID token em URL.
 */
@Component
class KeycloakSessionEnder implements RemoteSessionEnder {

	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	private final RestClient client;

	private final String logoutUri;

	KeycloakSessionEnder(AppSecurityProperties props) {
		this.logoutUri = ClientRegistrationConfiguration.logoutUri(props);
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
		factory.setReadTimeout(TIMEOUT);
		this.client = RestClient.builder()
			.requestFactory(factory)
			.defaultHeaders(headers -> headers.setBasicAuth(formEncoded(ClientRegistrationConfiguration.CLIENT_ID),
					formEncoded(props.keycloak().clientSecret())))
			.build();
	}

	/** RFC 6749 §2.3.1: id e secret vão codificados como formulário no Basic, como o login do Spring faz. */
	private static String formEncoded(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	@Override
	public void end(String refreshToken) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("client_id", ClientRegistrationConfiguration.CLIENT_ID);
		form.add("refresh_token", refreshToken);
		this.client.post().uri(this.logoutUri).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve()
			.toBodilessEntity();
	}

}
