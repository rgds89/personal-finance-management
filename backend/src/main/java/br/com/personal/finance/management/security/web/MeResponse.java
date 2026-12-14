package br.com.personal.finance.management.security.web;

import java.util.List;

import br.com.personal.finance.management.security.api.Permission;

/**
 * Resposta de {@code GET /api/me}. {@code memberId} e {@code memberName} podem ser nulos; o nome do membro
 * chega com a {@code MemberDirectoryPort} (história 9). {@code permissions} é o que a tela usa para esconder
 * itens (a barreira é o {@code @PreAuthorize}) e {@code csrfToken} vai no header {@code X-XSRF-TOKEN}.
 */
public record MeResponse(Long appUserId, String username, Long memberId, String memberName,
		List<Permission> permissions, String csrfToken) {
}
