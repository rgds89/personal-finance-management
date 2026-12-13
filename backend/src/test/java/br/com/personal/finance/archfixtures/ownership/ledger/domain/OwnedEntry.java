package br.com.personal.finance.archfixtures.ownership.ledger.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_entry")
public class OwnedEntry {

	@Id
	Long id;

}
