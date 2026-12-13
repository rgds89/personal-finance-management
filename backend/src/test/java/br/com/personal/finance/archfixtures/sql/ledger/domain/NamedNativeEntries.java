package br.com.personal.finance.archfixtures.sql.ledger.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.NamedNativeQuery;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_entry")
@NamedNativeQuery(name = "NamedNativeEntries.q0", query = "SELECT * FROM account")
@NamedNativeQuery(name = "NamedNativeEntries.q1", query = "SELECT * FROM account")
public class NamedNativeEntries {

	@Id
	Long id;

}
