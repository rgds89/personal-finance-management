package br.com.personal.finance.archfixtures.sql.ledger.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.NamedNativeQuery;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_entry")
@NamedNativeQuery(name = "NamedNativeEntry.all", query = "SELECT * FROM account")
public class NamedNativeEntry {

	@Id
	Long id;

}
