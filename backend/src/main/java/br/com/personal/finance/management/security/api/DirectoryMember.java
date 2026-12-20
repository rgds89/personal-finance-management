package br.com.personal.finance.management.security.api;

/** O que o {@code security} precisa saber de um membro. {@code person} é falso para o membro "Casa". */
public record DirectoryMember(Long id, String name, boolean person) {
}
