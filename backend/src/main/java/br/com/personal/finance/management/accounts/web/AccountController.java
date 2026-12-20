package br.com.personal.finance.management.accounts.web;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.personal.finance.management.accounts.application.AccountService;

/** Cadastros → Contas e cartões. Sem DELETE: desativar é PATCH com {@code active: false} (AD-6 do sistema). */
@RestController
@RequestMapping("/api/accounts")
class AccountController {

	private final AccountService accounts;

	AccountController(AccountService accounts) {
		this.accounts = accounts;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('account:read')")
	List<AccountResponse> list(@RequestParam(required = false) Boolean active) {
		return this.accounts.list(active).stream().map(AccountResponse::from).toList();
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('account:read')")
	AccountResponse get(@PathVariable Long id) {
		return AccountResponse.from(this.accounts.get(id));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('account:write')")
	AccountResponse create(@Valid @RequestBody CreateAccountRequest request) {
		return AccountResponse.from(this.accounts.create(request.toData()));
	}

	@PatchMapping("/{id}")
	@PreAuthorize("hasAuthority('account:write')")
	AccountResponse update(@PathVariable Long id, @Valid @RequestBody UpdateAccountRequest request) {
		return AccountResponse.from(this.accounts.update(id, request.version(), request.toData()));
	}

}
