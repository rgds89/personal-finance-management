package br.com.personal.finance.management.security.config;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/** Token sem máscara e aceito só no header: o parâmetro {@code _csrf} no corpo não vale (AD-9). */
class HeaderCsrfTokenRequestHandler extends CsrfTokenRequestAttributeHandler {

	@Override
	public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
		return request.getHeader(csrfToken.getHeaderName());
	}

}
