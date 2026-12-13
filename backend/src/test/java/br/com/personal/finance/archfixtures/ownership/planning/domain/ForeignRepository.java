package br.com.personal.finance.archfixtures.ownership.planning.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import br.com.personal.finance.archfixtures.ownership.ledger.domain.OwnedEntry;

public interface ForeignRepository extends JpaRepository<OwnedEntry, Long> {
}
