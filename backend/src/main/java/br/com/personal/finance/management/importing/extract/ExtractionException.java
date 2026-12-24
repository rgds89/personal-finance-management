package br.com.personal.finance.management.importing.extract;

/** O arquivo não entrega texto. Sem a causa: a mensagem dela pode trazer conteúdo do arquivo. */
public class ExtractionException extends Exception {

	public enum Reason {

		PASSWORD_REQUIRED, WRONG_PASSWORD, CORRUPTED, NO_TEXT

	}

	private final Reason reason;

	ExtractionException(Reason reason) {
		super(reason.name());
		this.reason = reason;
	}

	public Reason reason() {
		return this.reason;
	}

}
