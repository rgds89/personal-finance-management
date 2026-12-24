package br.com.personal.finance.management.importing.persist;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;

import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** As quatro colunas de autoria das tabelas do módulo (D23 do modelo). */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
abstract class Audited {

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	@LastModifiedDate
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	@CreatedBy
	@Column(name = "created_by_user_id", updatable = false)
	private Long createdByUserId;

	@LastModifiedBy
	@Column(name = "updated_by_user_id")
	private Long updatedByUserId;

}
