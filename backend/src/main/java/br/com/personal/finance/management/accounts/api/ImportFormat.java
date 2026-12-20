package br.com.personal.finance.management.accounts.api;

/** Os formatos de arquivo que o app sabe ler. Cada um vale para um tipo de conta. */
public enum ImportFormat {

	ITAU_CHECKING_PDF(AccountType.CHECKING, FileType.PDF),
	ITAU_CHECKING_OFX(AccountType.CHECKING, FileType.OFX),
	ITAU_CARD_PDF(AccountType.CREDIT_CARD, FileType.PDF),
	C6_CARD_PDF(AccountType.CREDIT_CARD, FileType.PDF);

	private final AccountType accountType;

	private final FileType fileType;

	ImportFormat(AccountType accountType, FileType fileType) {
		this.accountType = accountType;
		this.fileType = fileType;
	}

	public AccountType accountType() {
		return this.accountType;
	}

	public FileType fileType() {
		return this.fileType;
	}

}
