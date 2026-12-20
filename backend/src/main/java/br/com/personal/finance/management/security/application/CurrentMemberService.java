package br.com.personal.finance.management.security.application;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.personal.finance.management.security.api.DirectoryMember;
import br.com.personal.finance.management.security.api.MemberDirectoryPort;
import br.com.personal.finance.management.security.identity.AppUser;
import br.com.personal.finance.management.security.identity.AppUserRepository;

/**
 * O membro de um {@code app_user} como está agora no banco, e não como estava no login: quem se cadastra vê o próprio
 * nome sem entrar de novo.
 */
@Service
public class CurrentMemberService {

	private final AppUserRepository users;

	private final MemberDirectoryPort members;

	CurrentMemberService(AppUserRepository users, MemberDirectoryPort members) {
		this.users = users;
		this.members = members;
	}

	@Transactional(readOnly = true)
	public Optional<DirectoryMember> memberOf(Long appUserId) {
		return this.users.findById(appUserId).map(AppUser::getMemberId).flatMap(this.members::findMember);
	}

}
