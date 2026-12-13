package br.com.personal.finance.archfixtures.sql.ledger.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import org.hibernate.annotations.NamedNativeQuery;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_entry")
@NamedNativeQuery(name = "HibernateNativeEntry.q0", query = "SELECT * FROM account")
public class HibernateNativeEntry {

	@Id
	Long id;

}
