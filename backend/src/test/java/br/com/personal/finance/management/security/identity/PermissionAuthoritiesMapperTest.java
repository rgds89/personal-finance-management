package br.com.personal.finance.management.security.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;

/** AD-8: só o claim {@code permissions} vira authority. */
@ExtendWith(OutputCaptureExtension.class)
class PermissionAuthoritiesMapperTest {

	private final PermissionAuthoritiesMapper mapper = new PermissionAuthoritiesMapper();

	private List<String> map(List<String> permissions) {
		Instant now = Instant.parse("2026-12-13T12:00:00Z");
		Map<String, Object> claims = new HashMap<>(Map.of("sub", "sub-1"));
		if (permissions != null) {
			claims.put("permissions", permissions);
		}
		OidcUserAuthority user = new OidcUserAuthority(new OidcIdToken("t", now, now.plusSeconds(60), claims));
		return this.mapper.mapAuthorities(List.of(user, new SimpleGrantedAuthority("SCOPE_openid")))
			.stream()
			.map(GrantedAuthority::getAuthority)
			.toList();
	}

	@Test
	void onlyCatalogueValuesBecomeAuthoritiesWithoutRolePrefix(CapturedOutput output) {
		assertThat(map(List.of("account:read", "titular", "ledger:delete", "cash:write")))
			.containsExactly("account:read", "cash:write");
		assertThat(output).containsPattern("WARN.*'ledger:delete'").doesNotContain("titular");
	}

	@Test
	void withoutTheClaimThereIsNoAuthority() {
		assertThat(map(null)).isEmpty();
	}

}
