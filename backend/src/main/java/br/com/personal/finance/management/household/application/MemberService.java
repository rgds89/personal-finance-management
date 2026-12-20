package br.com.personal.finance.management.household.application;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.personal.finance.management.household.application.MemberRejectedException.Reason;
import br.com.personal.finance.management.household.domain.HouseholdMember;
import br.com.personal.finance.management.household.domain.HouseholdMemberRepository;
import br.com.personal.finance.management.household.domain.MemberType;
import br.com.personal.finance.management.security.api.AppUserRegistry;
import br.com.personal.finance.management.security.api.MemberLoginResult;

/** Cadastro de membros. O membro e o login dele mudam na mesma transação. */
@Service
public class MemberService {

	private final HouseholdMemberRepository members;

	private final AppUserRegistry appUsers;

	MemberService(HouseholdMemberRepository members, AppUserRegistry appUsers) {
		this.members = members;
		this.appUsers = appUsers;
	}

	/** @param active nulo traz todos; os seletores pedem só os ativos (AD-6 do sistema) */
	@Transactional(readOnly = true)
	public List<MemberView> list(Boolean active) {
		Map<Long, String> logins = this.appUsers.activeLogins();
		return this.members.findInDisplayOrder(active)
			.stream()
			.map(member -> view(member, logins.get(member.getId())))
			.toList();
	}

	@Transactional(readOnly = true)
	public MemberView get(Long id) {
		return view(find(id));
	}

	/** Todo membro nasce ativo; sem ordem, vai para o fim da lista. */
	@Transactional
	public MemberView create(MemberChange change) {
		if (this.members.existsByName(change.name())) {
			throw nameTaken();
		}
		Short order = change.sortOrder() != null ? change.sortOrder() : nextOrder();
		HouseholdMember member = this.members
			.saveAndFlush(new HouseholdMember(change.name(), change.type(), order));
		if (change.login() != null) {
			changeLogin(member, change.login());
		}
		return view(member);
	}

	@Transactional
	public MemberView update(Long id, MemberChange change) {
		HouseholdMember member = find(id);
		if (change.name() != null) {
			if (this.members.existsByNameAndIdNot(change.name(), id)) {
				throw nameTaken();
			}
			member.rename(change.name());
		}
		if (change.type() != null) {
			member.changeType(change.type());
		}
		if (change.sortOrder() != null) {
			member.moveTo(change.sortOrder());
		}
		if (change.active() != null) {
			member.setActive(change.active());
		}
		// O registro lê o tipo do membro já com a mudança deste pedido.
		this.members.flush();
		if (change.login() != null) {
			changeLogin(member, change.login());
		}
		else if (member.getType() == MemberType.HOUSEHOLD && this.appUsers.activeLogins().containsKey(id)) {
			throw loginNotForHousehold();
		}
		return view(member);
	}

	private void changeLogin(HouseholdMember member, String login) {
		MemberLoginResult result = this.appUsers.changeLogin(member.getId(), login);
		switch (result.status()) {
			case APPLIED -> {
			}
			case OTHER_MEMBER -> throw new MemberRejectedException(Reason.LOGIN_OF_ANOTHER_MEMBER,
					"Esse login já é de outro membro.");
			case NOT_A_PERSON -> throw loginNotForHousehold();
			case LOCKED -> throw new MemberRejectedException(Reason.LOGIN_LOCKED,
					"Este membro já entrou no app com o login “%s”, e só esse login pode ser usado por ele."
						.formatted(result.lockedUsername()));
			case OWN_LOGIN -> throw new MemberRejectedException(Reason.OWN_LOGIN,
					"Você não pode retirar o seu próprio login.");
		}
	}

	private HouseholdMember find(Long id) {
		return this.members.findById(id)
			.orElseThrow(() -> new MemberRejectedException(Reason.NOT_FOUND, "Membro não encontrado."));
	}

	private Short nextOrder() {
		int highest = this.members.highestSortOrder().orElse((short) 0);
		return (short) Math.min(highest + 1, Short.MAX_VALUE);
	}

	private MemberView view(HouseholdMember member) {
		return view(member, this.appUsers.activeLogins().get(member.getId()));
	}

	private static MemberView view(HouseholdMember member, String login) {
		return new MemberView(member.getId(), member.getName(), member.getType(), member.getSortOrder(),
				member.isActive(), login);
	}

	private static MemberRejectedException nameTaken() {
		return new MemberRejectedException(Reason.NAME_TAKEN, "Já existe um membro com esse nome.");
	}

	private static MemberRejectedException loginNotForHousehold() {
		return new MemberRejectedException(Reason.LOGIN_NOT_FOR_HOUSEHOLD,
				"Só um membro do tipo Pessoa pode ter login no app.");
	}

}
