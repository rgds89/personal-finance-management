package br.com.personal.finance.management.household.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import br.com.personal.finance.management.household.application.MemberChange;
import br.com.personal.finance.management.household.domain.MemberType;

record CreateMemberRequest(
		@NotBlank(message = "Informe o nome.") @Size(max = 60, message = "Use até 60 caracteres.") String name,
		@NotNull(message = "Informe o tipo.") MemberType type,
		@PositiveOrZero(message = "A ordem não pode ser negativa.") Short sortOrder,
		@Size(max = 255, message = "Use até 255 caracteres.") @Pattern(regexp = "[^\\s\\p{Z}]*",
				message = "O login não pode ter espaços.") String login) {

	CreateMemberRequest {
		name = name == null ? null : name.strip();
	}

	MemberChange toChange() {
		return new MemberChange(this.name, this.type, this.sortOrder, this.login, null);
	}

}
