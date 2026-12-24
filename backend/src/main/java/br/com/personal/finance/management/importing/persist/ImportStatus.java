package br.com.personal.finance.management.importing.persist;

/** Na v1 só {@code PROCESSING}, {@code COMPLETED} e {@code FAILED}; os outros são reservados (modelo, 3.3). */
public enum ImportStatus {

	PROCESSING, REVIEW_PENDING, COMPLETED, FAILED, ROLLED_BACK

}
