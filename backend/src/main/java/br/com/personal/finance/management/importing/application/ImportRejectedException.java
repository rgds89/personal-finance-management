package br.com.personal.finance.management.importing.application;

/** A importação não aconteceu. A mensagem é o motivo, em português, para o usuário final. */
public class ImportRejectedException extends RuntimeException {

	public enum Kind {

		/** O arquivo ou a conta não passaram. */
		REFUSED,
		/** Outra importação segura o portão. */
		BUSY,
		/** A falha aconteceu e não pôde ser registrada (AD-20 de importação). */
		NOT_RECORDED

	}

	private final Kind kind;

	private final Long batchId;

	ImportRejectedException(Kind kind, Long batchId, String reason) {
		super(reason);
		this.kind = kind;
		this.batchId = batchId;
	}

	public Kind kind() {
		return this.kind;
	}

	/** Nulo quando não há tentativa registrada: a recusa veio antes dela, ou a falha não pôde ser gravada. */
	public Long batchId() {
		return this.batchId;
	}

}
