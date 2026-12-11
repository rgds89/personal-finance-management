package br.com.personal.finance.management.security.api;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Catálogo de permissões da API (AD-8). Cada valor é um client role simples do
 * {@code finance-bff} no realm versionado ({@code docker/keycloak/realm-finance.json});
 * o {@code PermissionRealmSyncTest} falha se os dois conjuntos divergirem.
 * Permissão nova exige enum + realm + perfis no mesmo commit.
 */
public enum Permission {

	ACCOUNT_READ("account:read"),
	ACCOUNT_WRITE("account:write"),
	MEMBER_READ("member:read"),
	MEMBER_WRITE("member:write"),
	CATEGORY_READ("category:read"),
	CATEGORY_WRITE("category:write"),
	COUNTERPARTY_READ("counterparty:read"),
	COUNTERPARTY_WRITE("counterparty:write"),
	DEBT_READ("debt:read"),
	DEBT_WRITE("debt:write"),
	SETTINGS_READ("settings:read"),
	SETTINGS_WRITE("settings:write"),
	IMPORT_READ("import:read"),
	IMPORT_WRITE("import:write"),
	PLANNING_READ("planning:read"),
	PLANNING_WRITE("planning:write"),
	PAYROLL_READ("payroll:read"),
	PAYROLL_WRITE("payroll:write"),
	TRANSACTION_READ("transaction:read"),
	CLASSIFICATION_WRITE("classification:write"),
	CASH_WRITE("cash:write"),
	ADJUSTMENT_WRITE("adjustment:write"),
	INSIGHTS_READ("insights:read");

	private final String value;

	Permission(String value) {
		this.value = value;
	}

	/** Nome da permissão: o do client role no realm e a forma serializada em JSON. */
	@JsonValue
	public String value() {
		return value;
	}
}
