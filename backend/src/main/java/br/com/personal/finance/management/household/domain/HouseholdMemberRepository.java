package br.com.personal.finance.management.household.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HouseholdMemberRepository extends JpaRepository<HouseholdMember, Long> {

	/** Na ordem de exibição. {@code active} nulo traz todos. */
	@Query("""
			select m from HouseholdMember m
			where :active is null or m.active = :active
			order by m.sortOrder asc nulls last, m.name asc
			""")
	List<HouseholdMember> findInDisplayOrder(@Param("active") Boolean active);

	@Query("select max(m.sortOrder) from HouseholdMember m")
	Optional<Short> highestSortOrder();

	boolean existsByName(String name);

	boolean existsByNameAndIdNot(String name, Long id);

}
