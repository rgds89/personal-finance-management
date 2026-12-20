package br.com.personal.finance.management.security.api;

/**
 * Resultado de {@link AppUserRegistry#changeLogin}. {@code lockedUsername} só vem em {@link Status#LOCKED}: é o
 * username com que o membro já entrou, o único que ele pode usar.
 */
public record MemberLoginResult(Status status, String lockedUsername) {

	public enum Status {

		APPLIED,

		/** O username é de um {@code app_user} ligado a outro membro. */
		OTHER_MEMBER,

		/** Só membro {@code PERSON} tem login. */
		NOT_A_PERSON,

		/** O membro já entrou no app: o username não muda. */
		LOCKED,

		/** Quem está na sessão não retira o próprio login. */
		OWN_LOGIN

	}

}
