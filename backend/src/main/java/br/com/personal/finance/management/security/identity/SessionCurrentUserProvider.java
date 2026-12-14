package br.com.personal.finance.management.security.identity;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import br.com.personal.finance.management.security.api.CurrentUser;
import br.com.personal.finance.management.security.api.CurrentUserProvider;
import br.com.personal.finance.management.security.api.Permission;

/** {@code CurrentUser} a partir da sessão: o vínculo do login e as authorities calculadas nele (AD-11). */
@Component
class SessionCurrentUserProvider implements CurrentUserProvider {

	@Override
	public Optional<CurrentUser> currentUser() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof AppOidcUser principal)) {
			return Optional.empty();
		}
		Set<Permission> permissions = EnumSet.noneOf(Permission.class);
		for (GrantedAuthority authority : authentication.getAuthorities()) {
			PermissionAuthoritiesMapper.permission(authority.getAuthority()).ifPresent(permissions::add);
		}
		LinkedUser user = principal.linkedUser();
		return Optional.of(new CurrentUser(user.appUserId(), user.username(), user.memberId(), permissions));
	}

}
