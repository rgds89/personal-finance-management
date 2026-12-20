package br.com.personal.finance.management.household.web;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import br.com.personal.finance.management.household.application.MemberChange;
import br.com.personal.finance.management.household.domain.MemberType;

/** PATCH parcial: campo ausente ou {@code null} não muda, e {@code login} vazio retira o acesso. */
record UpdateMemberRequest(
		@Size(min = 1, max = 60, message = "O nome tem de 1 a 60 caracteres.") String name, MemberType type,
		@PositiveOrZero(message = "A ordem não pode ser negativa.") Short sortOrder,
		@Size(max = 255, message = "Use até 255 caracteres.") @Pattern(regexp = "[^\\s\\p{Z}]*",
				message = "O login não pode ter espaços.") String login,
		Boolean active) {

	UpdateMemberRequest {
		name = name == null ? null : name.strip();
	}

	MemberChange toChange() {
		return new MemberChange(this.name, this.type, this.sortOrder, this.login, this.active);
	}

}
