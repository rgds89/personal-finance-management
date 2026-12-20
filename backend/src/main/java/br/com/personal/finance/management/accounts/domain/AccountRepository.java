package br.com.personal.finance.management.accounts.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, Long> {

	/** Por nome. {@code active} nulo traz todas. */
	@Query("select a from Account a where :active is null or a.active = :active order by a.name asc")
	List<Account> findByName(@Param("active") Boolean active);

	boolean existsByName(String name);

	boolean existsByNameAndIdNot(String name, Long id);

}
