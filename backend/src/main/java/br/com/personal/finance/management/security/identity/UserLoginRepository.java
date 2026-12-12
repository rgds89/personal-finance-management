package br.com.personal.finance.management.security.identity;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface UserLoginRepository extends JpaRepository<UserLogin, Long> {

	Optional<UserLogin> findByIssuerAndSubject(String issuer, String subject);

}
