package br.com.personal.finance.management.accounts.application;

/** Um cartão como veio no pedido. Sem {@code id}, é novo. */
public record CardData(Long id, String lastDigits, Long memberId, String label) {
}
