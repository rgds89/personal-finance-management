package br.com.personal.finance.management.importing.persist;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportBatchRepository extends JpaRepository<ImportBatch, Long> {

	/** O mesmo arquivo já entrou na conta, ou está entrando desde depois de {@code since} (AD-15 de importação). */
	@Query("""
			select count(b) > 0 from ImportBatch b where b.accountId = :accountId and b.fileSha256 = :sha256
			and (b.status = br.com.personal.finance.management.importing.persist.ImportStatus.COMPLETED
				or b.status = br.com.personal.finance.management.importing.persist.ImportStatus.PROCESSING
					and b.startedAt >= :since)""")
	boolean blocksNewImport(@Param("accountId") Long accountId, @Param("sha256") String sha256,
			@Param("since") LocalDateTime since);

	List<ImportBatch> findByStatusAndStartedAtBefore(ImportStatus status, LocalDateTime before);

}
