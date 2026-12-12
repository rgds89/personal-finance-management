package br.com.personal.finance.management.security.config;

import java.util.List;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.personal.finance.management.security.identity.IdentityLinkService;
import br.com.personal.finance.management.security.identity.LinkingOidcUserService;

/**
 * Filter chain do BFF (AD-1, AD-6, AD-10). Autorização por caminho, nesta ordem: o fluxo de login e o health
 * liberados; {@code /api/me} e o Swagger com sessão; o resto de {@code /api/**} com sessão; qualquer outro
 * caminho negado. A API nunca redireciona: sem sessão, {@code /api/**} responde 401.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableConfigurationProperties(AppSecurityProperties.class)
class SecurityConfiguration {

	private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

	static final String LOGIN_FAILURE_REASON = "falha-login";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AppSecurityProperties props,
			ClientRegistrationRepository registrations, IdentityLinkService linkService) throws Exception {
		LinkingOidcUserService oidcUserService = new LinkingOidcUserService(linkService,
				ClientRegistrationConfiguration.issuer(props), props.bootstrapUsername());

		http
			.cors(cors -> cors.configurationSource(corsConfigurationSource(props)))
			.requestCache(cache -> cache.requestCache(new NullRequestCache()))
			.authorizeHttpRequests(auth -> auth
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers("/oauth2/authorization/**", "/login/oauth2/code/**", "/actuator/health").permitAll()
				.requestMatchers("/api/me", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").authenticated()
				.requestMatchers("/api/**").authenticated()
				.anyRequest().denyAll())
			.exceptionHandling(ex -> ex.defaultAuthenticationEntryPointFor(unauthorizedEntryPoint(),
					PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
			.oauth2Login(login -> login
				.authorizationEndpoint(endpoint -> endpoint
					.authorizationRequestResolver(authorizationRequestResolver(registrations)))
				.userInfoEndpoint(userInfo -> userInfo.oidcUserService(oidcUserService))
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

	/** Um único handler para qualquer falha do fluxo: volta ao front com o motivo. Os motivos finos são da história 5. */
	static AuthenticationFailureHandler loginFailureHandler(AppSecurityProperties props) {
		return (request, response, exception) -> {
			String code = exception instanceof OAuth2AuthenticationException oauth ? oauth.getError().getErrorCode() : "-";
			log.warn("Falha no fluxo de login: {} ({})", exception.getClass().getSimpleName(), code);
			String target = UriComponentsBuilder.fromUriString(props.frontendUrl())
				.queryParam("login-erro", LOGIN_FAILURE_REASON)
				.build()
				.toUriString();
			response.sendRedirect(target);
		};
	}

	/** 401 {@code application/problem+json}, sem {@code Location} (AD-6). Os tipos completos do AD-15 são da história 4. */
	static AuthenticationEntryPoint unauthorizedEntryPoint() {
		return (HttpServletRequest request, HttpServletResponse response, AuthenticationException ex) -> {
			response.setStatus(HttpStatus.UNAUTHORIZED.value());
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.setCharacterEncoding("UTF-8");
			response.getWriter()
				.write("{\"type\":\"urn:pfm:auth:nao-autenticado\",\"title\":\"Não autenticado\",\"status\":401,"
						+ "\"detail\":\"Entre para continuar.\"}");
		};
	}

	/** CORS só para a origem do Flutter, com credenciais; nunca {@code *} (AD-10). */
	static CorsConfigurationSource corsConfigurationSource(AppSecurityProperties props) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(List.of(props.frontendOrigin()));
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
		cors.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN"));
		cors.setAllowCredentials(true);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", cors);
		return source;
	}

}
