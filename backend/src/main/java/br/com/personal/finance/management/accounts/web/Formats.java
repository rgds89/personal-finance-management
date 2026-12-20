package br.com.personal.finance.management.accounts.web;

/** Os formatos de texto dos campos de dinheiro (AD-6 do sistema) e as mensagens deles. */
final class Formats {

	static final String AMOUNT = "-?[0-9]{1,13}\\.[0-9]{2}";

	static final String AMOUNT_MESSAGE = "Informe um valor com duas casas.";

	static final String POSITIVE_AMOUNT = "[0-9]{1,13}\\.[0-9]{2}";

	static final String POSITIVE_AMOUNT_MESSAGE = "Informe um valor com duas casas, sem sinal.";

	static final String DAY_MESSAGE = "O dia vai de 1 a 31.";

	private Formats() {
	}

}
