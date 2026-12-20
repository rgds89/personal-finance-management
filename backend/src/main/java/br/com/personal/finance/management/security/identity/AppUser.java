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

/** Usuário do domínio (AD-3). Só o módulo security grava esta tabela. */
@Entity
@Table(name = "app_user")
@EntityListeners(AuditingEntityListener.class)
public class AppUser {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true)
	private String username;

	@Column(name = "member_id")
	private Long memberId;

	@Column(nullable = false)
	private boolean active;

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

	protected AppUser() {
	}

	public AppUser(String username) {
		this.username = username;
		this.active = true;
	}

	/** O pré-cadastro: já nasce ligado ao membro. */
	public AppUser(String username, Long memberId) {
		this(username);
		this.memberId = memberId;
	}

	/** Liga a um membro e devolve o acesso. */
	void linkTo(Long memberId) {
		this.memberId = memberId;
		this.active = true;
	}

	void unlinkMember() {
		this.memberId = null;
	}

	/** Só antes do primeiro login: o username serve ao vínculo do passo 3 do AD-4. */
	void rename(String username) {
		this.username = username;
	}

	void activate() {
		this.active = true;
	}

	/** Vale no próximo login (AD-5). */
	void deactivate() {
		this.active = false;
	}

	public Long getId() {
		return id;
	}

	public String getUsername() {
		return username;
	}

	public Long getMemberId() {
		return memberId;
	}

	public boolean isActive() {
		return active;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

}
