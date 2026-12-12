package br.com.personal.finance.management.security.identity;

import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import java.util.Collection;
import org.springframework.security.core.GrantedAuthority;

/** Principal da sessão: o usuário OIDC mais o usuário do domínio ao qual o login foi vinculado. */
public class AppOidcUser extends DefaultOidcUser {

	private static final long serialVersionUID = 1L;

	private final LinkedUser linkedUser;

	public AppOidcUser(Collection<? extends GrantedAuthority> authorities, OidcIdToken idToken, OidcUserInfo userInfo,
			LinkedUser linkedUser) {
		super(authorities, idToken, userInfo, "preferred_username");
		this.linkedUser = linkedUser;
	}

	public LinkedUser linkedUser() {
		return linkedUser;
	}

}
