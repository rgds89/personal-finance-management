package br.com.personal.finance.management.security.identity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Identidade externa ligada a um {@link AppUser}: o par (issuer, subject) do Keycloak (AD-3). */
@Entity
@Table(name = "user_login")
@EntityListeners(AuditingEntityListener.class)
public class UserLogin {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "app_user_id", nullable = false)
	private Long appUserId;

	@Column(nullable = false)
	private String issuer;

	@Column(nullable = false)
	private String subject;

	@Column(name = "last_login_at")
	private LocalDateTime lastLoginAt;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	@LastModifiedDate
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	protected UserLogin() {
	}

	public UserLogin(Long appUserId, String issuer, String subject, LocalDateTime lastLoginAt) {
		this.appUserId = appUserId;
		this.issuer = issuer;
		this.subject = subject;
		this.lastLoginAt = lastLoginAt;
	}

	public Long getAppUserId() {
		return appUserId;
	}

	public String getIssuer() {
		return issuer;
	}

	public String getSubject() {
		return subject;
	}

	public LocalDateTime getLastLoginAt() {
		return lastLoginAt;
	}

	public void registerLogin(LocalDateTime at) {
		this.lastLoginAt = at;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

}
