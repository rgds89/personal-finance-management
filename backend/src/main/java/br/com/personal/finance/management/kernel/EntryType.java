package br.com.personal.finance.management.kernel;

/** O tipo canônico de um lançamento lido do banco (AD-16 de importação). Valor novo só com versão nova do leitor. */
public enum EntryType {

	DEBIT_PURCHASE, PIX_SENT, PIX_RECEIVED, PIX_QR_PAYMENT, PIX_SENT_WITH_CARD, CARD_CREDIT_RELEASED, BOLETO_PAYMENT,
	CARD_STATEMENT_PAYMENT, AUTO_DEBIT, SALARY, YIELD, INVESTMENT_APPLICATION, INVESTMENT_REDEMPTION, REFUND,
	PIX_RETURNED, OTHER_OUT, OTHER_IN

}
