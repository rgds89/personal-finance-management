package br.com.personal.finance.management.security.api;

import java.util.Set;

/**
 * Quem está na sessão (AD-11 do spine de segurança). É a única forma de um módulo de domínio saber o usuário:
 * campos de autoria vêm daqui, nunca de um DTO de entrada. {@code memberId} pode ser nulo.
 */
public record CurrentUser(Long appUserId, String username, Long memberId, Set<Permission> permissions) {

	public CurrentUser {
		permissions = Set.copyOf(permissions);
	}

}
