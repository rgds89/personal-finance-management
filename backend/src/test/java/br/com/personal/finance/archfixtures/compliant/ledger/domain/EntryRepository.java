package br.com.personal.finance.archfixtures.compliant.ledger.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EntryRepository extends JpaRepository<Entry, Long> {
}
