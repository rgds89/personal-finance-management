package br.com.personal.finance.management.household.web;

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

import br.com.personal.finance.management.household.application.MemberService;

/** Cadastros → Membros. Sem DELETE: desativar é PATCH com {@code active: false} (AD-6 do sistema). */
@RestController
@RequestMapping("/api/members")
class MemberController {

	private final MemberService members;

	MemberController(MemberService members) {
		this.members = members;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('member:read')")
	List<MemberResponse> list(@RequestParam(required = false) Boolean active) {
		return this.members.list(active).stream().map(MemberResponse::from).toList();
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('member:read')")
	MemberResponse get(@PathVariable Long id) {
		return MemberResponse.from(this.members.get(id));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('member:write')")
	MemberResponse create(@Valid @RequestBody CreateMemberRequest request) {
		return MemberResponse.from(this.members.create(request.toChange()));
	}

	@PatchMapping("/{id}")
	@PreAuthorize("hasAuthority('member:write')")
	MemberResponse update(@PathVariable Long id, @Valid @RequestBody UpdateMemberRequest request) {
		return MemberResponse.from(this.members.update(id, request.toChange()));
	}

}
