package br.com.personal.finance.management.household.application;

import br.com.personal.finance.management.household.domain.MemberType;

/** O membro como sai do {@code application}. {@code login} é nulo quando ele não tem acesso ao app. */
public record MemberView(Long id, String name, MemberType type, Short sortOrder, boolean active, String login) {
}
