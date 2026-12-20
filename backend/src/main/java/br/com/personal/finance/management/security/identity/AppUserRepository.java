package br.com.personal.finance.management.security.identity;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

	Optional<AppUser> findByUsername(String username);

	Optional<AppUser> findByMemberId(Long memberId);

	List<AppUser> findByActiveTrueAndMemberIdIsNotNull();

}
