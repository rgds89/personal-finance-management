package br.com.personal.finance.management.accounts.application;

/**
 * Recusa de uma regra do cadastro de contas. Desfaz a transação inteira: nada do pedido fica gravado. A mensagem é o
 * texto mostrado ao usuário.
 */
public class AccountRejectedException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public enum Reason {

		NOT_FOUND, NAME_TAKEN, TYPE_CHANGE, FORMAT_OF_ANOTHER_TYPE, FILE_TYPE_REPEATED, CARD_ONLY_FIELD,
		RESERVE_OUTSIDE_INVESTMENT, REFERENCE_ON_CARD, MEMBER_NOT_FOUND, PAYMENT_ACCOUNT_NOT_FOUND,
		PAYMENT_ACCOUNT_NOT_CHECKING, CARD_DIGITS_REPEATED, CARD_NOT_FOUND, GUARD_REFUSED, OPENING_BALANCE_WITHOUT_DATE

	}

	private final Reason reason;

	AccountRejectedException(Reason reason, String message) {
		super(message);
		this.reason = reason;
	}

	public Reason reason() {
		return this.reason;
	}

}
