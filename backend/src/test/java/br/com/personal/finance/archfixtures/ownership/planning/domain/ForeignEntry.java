package br.com.personal.finance.archfixtures.ownership.planning.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_entry")
public class ForeignEntry {

	@Id
	Long id;

}
