package br.com.personal.finance.management.security.identity;

import org.springframework.data.jpa.repository.JpaRepository;

interface AuditProbeRepository extends JpaRepository<AuditProbe, Long> {

}
