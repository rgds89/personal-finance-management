package br.com.personal.finance.management.household.application;

/**
 * Recusa de uma regra do cadastro de membros. Desfaz a transação inteira: nada do pedido fica gravado. A mensagem é
 * o texto mostrado ao usuário.
 */
public class MemberRejectedException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public enum Reason {

		NOT_FOUND, NAME_TAKEN, LOGIN_OF_ANOTHER_MEMBER, LOGIN_NOT_FOR_HOUSEHOLD, LOGIN_LOCKED, OWN_LOGIN

	}

	private final Reason reason;

	MemberRejectedException(Reason reason, String message) {
		super(message);
		this.reason = reason;
	}

	public Reason reason() {
		return this.reason;
	}

}
