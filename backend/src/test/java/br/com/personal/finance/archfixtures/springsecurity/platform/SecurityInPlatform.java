package br.com.personal.finance.archfixtures.springsecurity.platform;

import org.springframework.security.core.Authentication;

public class SecurityInPlatform {

	public String name(Authentication authentication) {
		return authentication.getName();
	}

}
