package br.com.personal.finance.management.accounts.application;

/**
 * Um campo opcional presente num pedido; {@code value} nulo o limpa. O pedido que não traz o campo passa o próprio
 * {@code Patch} nulo.
 */
public record Patch<T>(T value) {
}
