package br.com.personal.finance.management.security.config;

import java.util.List;

import jakarta.servlet.DispatcherType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.personal.finance.management.security.application.IdentityLinkService;
import br.com.personal.finance.management.security.identity.LoginRejectedException;
import br.com.personal.finance.management.security.identity.PermissionAuthoritiesMapper;
import br.com.personal.finance.management.security.web.SecurityProblemHandler;

/**
 * Filter chain do BFF (AD-1, AD-6, AD-8, AD-9, AD-10, AD-15). Autorização por caminho, nesta ordem: o fluxo de
 * login e o health liberados; {@code /api/me} e o Swagger com sessão; o resto de {@code /api/**} com sessão e a
 * permissão do método ({@code @PreAuthorize}); qualquer outro caminho negado. Só o fluxo de login redireciona:
 * sem sessão, todo o resto responde 401. Cabeçalhos de segurança são os padrão do Spring Security (AD-13).
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(AppSecurityProperties.class)
class SecurityConfiguration {

	private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

	/** O nome que o Flutter envia (AD-9); o padrão do repositório de sessão é {@code X-CSRF-TOKEN}. */
	static final String CSRF_HEADER = "X-XSRF-TOKEN";

	/** O client autorizado, com o refresh token do logout, fica só na sessão HTTP (AD-1), nunca em memória por usuário. */
	@Bean
	OAuth2AuthorizedClientRepository authorizedClientRepository() {
		return new HttpSessionOAuth2AuthorizedClientRepository();
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AppSecurityProperties props,
			ClientRegistrationRepository registrations, IdentityLinkService linkService,
			OAuth2AuthorizedClientRepository authorizedClients) throws Exception {
		LinkingOidcUserService oidcUserService = new LinkingOidcUserService(linkService,
				ClientRegistrationConfiguration.issuer(props), props.bootstrapUsername());

		SecurityProblemHandler problems = new SecurityProblemHandler();

		http
			.cors(cors -> cors.configurationSource(corsConfigurationSource(props)))
			.csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository())
				.csrfTokenRequestHandler(new HeaderCsrfTokenRequestHandler()))
			// O /logout padrão do Spring redireciona; o logout do app é POST /api/logout (AD-12).
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(cache -> cache.requestCache(new NullRequestCache()))
			.authorizeHttpRequests(auth -> auth
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers("/oauth2/authorization/**", "/login/oauth2/code/**", "/actuator/health").permitAll()
				.requestMatchers("/api/me", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").authenticated()
				.requestMatchers("/api/**").authenticated()
				.anyRequest().denyAll())
			.exceptionHandling(ex -> ex.authenticationEntryPoint(problems).accessDeniedHandler(problems))
			.oauth2Login(login -> login
				.authorizedClientRepository(authorizedClients)
				.authorizationEndpoint(endpoint -> endpoint
					.authorizationRequestResolver(authorizationRequestResolver(registrations)))
				.userInfoEndpoint(userInfo -> userInfo.oidcUserService(oidcUserService)
					.userAuthoritiesMapper(new PermissionAuthoritiesMapper()))
				.defaultSuccessUrl(props.frontendUrl(), true)
				.failureHandler(loginFailureHandler(props)));
		return http.build();
	}

	/** Toda requisição de autorização leva {@code prompt=login} e PKCE S256 (cliente confidencial não o recebe por padrão). */
	static OAuth2AuthorizationRequestResolver authorizationRequestResolver(ClientRegistrationRepository registrations) {
		DefaultOAuth2AuthorizationRequestResolver resolver = new DefaultOAuth2AuthorizationRequestResolver(
				registrations, "/oauth2/authorization");
		resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce()
			.andThen(builder -> builder.additionalParameters(params -> params.put("prompt", "login"))));
		return resolver;
	}

	/**
	 * Um único handler para qualquer falha do fluxo (AD-4): volta ao front com o motivo. Só a falha de vínculo traz
	 * um motivo próprio; qualquer outra (iss errado, token inválido, erro do Keycloak) é {@code falha-login}.
	 */
	static AuthenticationFailureHandler loginFailureHandler(AppSecurityProperties props) {
		return (request, response, exception) -> {
			String code = exception instanceof OAuth2AuthenticationException oauth ? oauth.getError().getErrorCode() : "-";
			log.warn("Falha no fluxo de login: {} ({})", exception.getClass().getSimpleName(), code);
			String reason = exception instanceof LoginRejectedException rejected ? rejected.reason()
					: LoginRejectedException.LOGIN_FAILED;
			String target = UriComponentsBuilder.fromUriString(props.frontendUrl())
				.queryParam("login-erro", reason)
				.build()
				.toUriString();
			response.sendRedirect(target);
		};
	}

	private static HttpSessionCsrfTokenRepository csrfTokenRepository() {
		HttpSessionCsrfTokenRepository repository = new HttpSessionCsrfTokenRepository();
		repository.setHeaderName(CSRF_HEADER);
		return repository;
	}

	/** CORS só para a origem do Flutter, com credenciais; nunca {@code *} (AD-10). */
	static CorsConfigurationSource corsConfigurationSource(AppSecurityProperties props) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(List.of(props.frontendOrigin()));
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
		cors.setAllowedHeaders(List.of("Content-Type", CSRF_HEADER));
		cors.setAllowCredentials(true);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", cors);
		return source;
	}

}
