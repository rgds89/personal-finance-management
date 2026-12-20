package br.com.personal.finance.management.household.application;

import br.com.personal.finance.management.household.domain.MemberType;

/** O que se quer mudar num membro. Campo nulo não muda; {@code login} vazio retira o acesso. */
public record MemberChange(String name, MemberType type, Short sortOrder, String login, Boolean active) {
}
