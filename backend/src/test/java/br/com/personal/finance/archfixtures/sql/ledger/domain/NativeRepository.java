package br.com.personal.finance.archfixtures.sql.ledger.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NativeRepository extends JpaRepository<Entry, Long> {

	@Query(value = "SELECT * FROM ledger_entry", nativeQuery = true)
	Entry any();

}
