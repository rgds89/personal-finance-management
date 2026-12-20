package br.com.personal.finance.management.accounts.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import br.com.personal.finance.management.accounts.application.CardData;

record CardRequest(Long id,
		@NotNull(message = "Informe os 4 últimos dígitos.") @Pattern(regexp = "[0-9]{4}",
				message = "Informe os 4 últimos dígitos.") String lastDigits,
		Long memberId, @Size(max = 60, message = "Use até 60 caracteres.") String label) {

	CardRequest {
		label = label == null || label.isBlank() ? null : label.strip();
	}

	CardData toData() {
		return new CardData(this.id, this.lastDigits, this.memberId, this.label);
	}

}
