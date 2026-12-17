package br.com.personal.finance.management.security.application;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.personal.finance.management.security.identity.AppUser;
import br.com.personal.finance.management.security.identity.AppUserRepository;
import br.com.personal.finance.management.security.identity.LinkedUser;
import br.com.personal.finance.management.security.identity.LoginRejectedException;
import br.com.personal.finance.management.security.identity.UserLogin;
import br.com.personal.finance.management.security.identity.UserLoginRepository;

/**
 * Vínculo no login (AD-4):
 * <ol>
 * <li>{@code user_login} por (issuer, sub) encontrado: o {@code app_user} precisa estar ativo;</li>
 * <li>não encontrado, {@code app_user} vazio e username = bootstrap: cria {@code app_user} e {@code user_login};</li>
 * <li>não encontrado e {@code app_user} ativo com o username e sem {@code user_login} do issuer: cria o
 * {@code user_login} (o pré-cadastro);</li>
 * <li>qualquer outro caso falha.</li>
 * </ol>
 * O {@code issuer} é sempre o configurado.
 */
@Service
public class IdentityLinkService {

	private static final Logger log = LoggerFactory.getLogger(IdentityLinkService.class);

	private final AppUserRepository users;

	private final UserLoginRepository logins;

	private final Clock clock;

	IdentityLinkService(AppUserRepository users, UserLoginRepository logins, Clock clock) {
		this.users = users;
		this.logins = logins;
		this.clock = clock;
	}

	@Transactional
	public LinkedUser link(String issuer, String subject, String preferredUsername, String bootstrapUsername) {
		String username = preferredUsername == null ? "" : preferredUsername.toLowerCase(Locale.ROOT);
		LocalDateTime now = LocalDateTime.now(clock);

		Optional<UserLogin> existing = logins.findByIssuerAndSubject(issuer, subject);
		if (existing.isPresent()) {
			AppUser user = users.findById(existing.get().getAppUserId()).orElseThrow();
			if (!user.isActive()) {
				throw reject(LoginRejectedException.USER_INACTIVE, username);
			}
			existing.get().registerLogin(now);
			return linked(user);
		}

		if (!username.isEmpty() && users.count() == 0 && username.equals(bootstrapUsername.trim().toLowerCase(Locale.ROOT))) {
			AppUser user = users.save(new AppUser(username));
			logins.save(new UserLogin(user.getId(), issuer, subject, now));
			log.info("Primeiro login: usuário de bootstrap '{}' vinculado ao app", username);
			return linked(user);
		}

		Optional<AppUser> preRegistered = username.isEmpty() ? Optional.empty() : users.findByUsername(username);
		if (preRegistered.isEmpty()) {
			throw reject(LoginRejectedException.USER_NOT_REGISTERED, username);
		}
		AppUser user = preRegistered.get();
		if (!user.isActive()) {
			throw reject(LoginRejectedException.USER_INACTIVE, username);
		}
		if (logins.existsByAppUserIdAndIssuer(user.getId(), issuer)) {
			// Outra conta do Keycloak com o mesmo username não assume um app_user já vinculado.
			throw reject(LoginRejectedException.LOGIN_FAILED, username);
		}
		logins.save(new UserLogin(user.getId(), issuer, subject, now));
		log.info("Primeiro login: usuário pré-cadastrado '{}' vinculado ao app", username);
		return linked(user);
	}

	private static LinkedUser linked(AppUser user) {
		return new LinkedUser(user.getId(), user.getUsername(), user.getMemberId());
	}

	private static LoginRejectedException reject(String reason, String username) {
		log.warn("Login recusado para '{}': {}", username, reason);
		return new LoginRejectedException(reason, username);
	}

}
