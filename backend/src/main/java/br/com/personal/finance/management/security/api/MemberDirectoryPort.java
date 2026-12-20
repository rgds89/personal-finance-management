package br.com.personal.finance.management.security.api;

import java.util.Optional;

/**
 * Porta para cima (AD-1 do sistema): o {@code security} pergunta pelo membro e o {@code household} responde. Serve ao
 * {@code memberName} do {@code /api/me} e à regra de que só membro {@code PERSON} tem login.
 */
public interface MemberDirectoryPort {

	Optional<DirectoryMember> findMember(Long memberId);

}
