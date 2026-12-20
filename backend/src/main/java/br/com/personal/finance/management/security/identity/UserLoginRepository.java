package br.com.personal.finance.management.security.identity;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserLoginRepository extends JpaRepository<UserLogin, Long> {

	Optional<UserLogin> findByIssuerAndSubject(String issuer, String subject);

	boolean existsByAppUserIdAndIssuer(Long appUserId, String issuer);

	/** Já entrou no app alguma vez, por qualquer issuer. */
	boolean existsByAppUserId(Long appUserId);

}
