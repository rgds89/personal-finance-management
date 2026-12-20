package br.com.personal.finance.management.household.web;

import br.com.personal.finance.management.household.application.MemberView;
import br.com.personal.finance.management.household.domain.MemberType;

record MemberResponse(Long id, String name, MemberType type, Short sortOrder, boolean active, String login) {

	static MemberResponse from(MemberView member) {
		return new MemberResponse(member.id(), member.name(), member.type(), member.sortOrder(), member.active(),
				member.login());
	}

}
