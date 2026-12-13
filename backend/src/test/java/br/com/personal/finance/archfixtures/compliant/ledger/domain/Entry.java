package br.com.personal.finance.archfixtures.compliant.ledger.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_entry")
public class Entry {

	@Id
	Long id;

}
