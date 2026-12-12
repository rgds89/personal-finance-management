package br.com.personal.finance.management.security.web;

/**
 * Resposta de {@code GET /api/me}. {@code memberId} e {@code memberName} podem ser nulos; o nome do membro
 * chega com a {@code MemberDirectoryPort} (história 9). {@code permissions} e {@code csrfToken} entram na história 4.
 */
public record MeResponse(Long appUserId, String username, Long memberId, String memberName) {
}
