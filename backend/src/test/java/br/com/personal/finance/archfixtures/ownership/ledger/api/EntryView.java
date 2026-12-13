package br.com.personal.finance.archfixtures.ownership.ledger.api;

import java.util.List;
import br.com.personal.finance.archfixtures.ownership.ledger.domain.OwnedEntry;

public record EntryView(List<OwnedEntry> entries) {
}
