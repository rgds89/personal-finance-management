package br.com.personal.finance.archfixtures.ownership.ledger.web;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_entry")
public class EntryInWeb {

	@Id
	Long id;

}
