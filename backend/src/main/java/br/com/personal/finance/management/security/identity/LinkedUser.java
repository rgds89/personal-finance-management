package br.com.personal.finance.management.security.identity;

import java.io.Serializable;

/** Resultado do vínculo: o usuário do domínio ao qual o login pertence. Vai para a sessão HTTP, por isso é serializável. */
public record LinkedUser(Long appUserId, String username, Long memberId) implements Serializable {
}
