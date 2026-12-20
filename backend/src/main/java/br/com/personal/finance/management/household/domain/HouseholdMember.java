package br.com.personal.finance.management.household.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Membro da família (modelo, 3.1). Não tem exclusão: desativar o tira dos seletores (AD-6 do sistema). */
@Entity
@Table(name = "household_member")
@EntityListeners(AuditingEntityListener.class)
public class HouseholdMember {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 60)
	private String name;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 30)
	private MemberType type;

	@Column(nullable = false)
	private boolean active;

	@Column(name = "sort_order")
	private Short sortOrder;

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

	protected HouseholdMember() {
	}

	public HouseholdMember(String name, MemberType type, Short sortOrder) {
		this.name = name;
		this.type = type;
		this.sortOrder = sortOrder;
		this.active = true;
	}

	public void rename(String name) {
		this.name = name;
	}

	public void changeType(MemberType type) {
		this.type = type;
	}

	public void moveTo(Short sortOrder) {
		this.sortOrder = sortOrder;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public MemberType getType() {
		return type;
	}

	public boolean isActive() {
		return active;
	}

	public Short getSortOrder() {
		return sortOrder;
	}

}
