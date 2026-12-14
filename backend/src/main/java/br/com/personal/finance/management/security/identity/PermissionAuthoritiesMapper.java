package br.com.personal.finance.management.security.identity;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;

import br.com.personal.finance.management.security.api.Permission;

/**
 * As authorities da sessão vêm só do claim {@code permissions} do ID token (AD-8), sem prefixo {@code ROLE_}.
 * Nome sem {@code :} é perfil e é ignorado em silêncio; nome com {@code :} fora do enum é ignorado com aviso.
 */
public class PermissionAuthoritiesMapper implements GrantedAuthoritiesMapper {

	static final String CLAIM = "permissions";

	private static final Logger log = LoggerFactory.getLogger(PermissionAuthoritiesMapper.class);

	private static final Map<String, Permission> BY_VALUE = Arrays.stream(Permission.values())
		.collect(Collectors.toUnmodifiableMap(Permission::value, Function.identity()));

	@Override
	public Collection<? extends GrantedAuthority> mapAuthorities(Collection<? extends GrantedAuthority> authorities) {
		Set<GrantedAuthority> mapped = new LinkedHashSet<>();
		for (GrantedAuthority authority : authorities) {
			if (authority instanceof OidcUserAuthority oidc) {
				for (String name : names(oidc)) {
					if (BY_VALUE.containsKey(name)) {
						mapped.add(new SimpleGrantedAuthority(name));
					}
					else if (name.contains(":")) {
						log.warn("Permissão desconhecida no claim {}: '{}'", CLAIM, name);
					}
				}
			}
		}
		return mapped;
	}

	/** A permissão com este nome, se o nome é do catálogo. */
	static Optional<Permission> permission(String name) {
		return Optional.ofNullable(name).map(BY_VALUE::get);
	}

	private static List<String> names(OidcUserAuthority authority) {
		List<String> names = authority.getIdToken().getClaimAsStringList(CLAIM);
		return names == null ? List.of() : names;
	}

}
