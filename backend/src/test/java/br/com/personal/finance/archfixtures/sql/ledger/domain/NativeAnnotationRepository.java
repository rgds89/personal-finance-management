package br.com.personal.finance.archfixtures.sql.ledger.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;

public interface NativeAnnotationRepository extends JpaRepository<Entry, Long> {

	@NativeQuery("SELECT * FROM ledger_entry")
	Entry first();

}
