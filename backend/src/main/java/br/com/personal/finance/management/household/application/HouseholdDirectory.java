package br.com.personal.finance.management.household.application;

import java.util.Optional;

import org.springframework.stereotype.Component;

import br.com.personal.finance.management.household.api.MemberLookup;
import br.com.personal.finance.management.household.domain.HouseholdMemberRepository;
import br.com.personal.finance.management.household.domain.MemberType;
import br.com.personal.finance.management.security.api.DirectoryMember;
import br.com.personal.finance.management.security.api.MemberDirectoryPort;

/**
 * A porta que o {@code security} declara e a consulta que o {@code household} oferece. Fica fora do
 * {@link MemberService}, que usa o {@code AppUserRegistry}: juntas numa classe, fechariam um ciclo de beans.
 */
@Component
class HouseholdDirectory implements MemberDirectoryPort, MemberLookup {

	private final HouseholdMemberRepository members;

	HouseholdDirectory(HouseholdMemberRepository members) {
		this.members = members;
	}

	@Override
	public boolean exists(Long memberId) {
		return this.members.existsById(memberId);
	}

	@Override
	public Optional<DirectoryMember> findMember(Long memberId) {
		return this.members.findById(memberId)
			.map(member -> new DirectoryMember(member.getId(), member.getName(),
					member.getType() == MemberType.PERSON));
	}

}
