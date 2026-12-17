package br.com.personal.finance.management.security.identity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Entidade só de teste sobre {@code household_member}, que já tem as colunas de autoria (AD-3): prova a auditoria
 * antes de existir um módulo de domínio que grave.
 */
@Entity
@Table(name = "household_member")
@EntityListeners(AuditingEntityListener.class)
class AuditProbe {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	private String type = "PERSON";

	private boolean active = true;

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

	protected AuditProbe() {
	}

	AuditProbe(String name) {
		this.name = name;
	}

	void rename(String name) {
		this.name = name;
	}

}
