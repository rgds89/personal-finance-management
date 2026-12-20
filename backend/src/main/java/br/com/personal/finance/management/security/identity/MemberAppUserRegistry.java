package br.com.personal.finance.management.security.identity;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import br.com.personal.finance.management.security.api.AppUserRegistry;
import br.com.personal.finance.management.security.api.CurrentUser;
import br.com.personal.finance.management.security.api.CurrentUserProvider;
import br.com.personal.finance.management.security.api.DirectoryMember;
import br.com.personal.finance.management.security.api.MemberDirectoryPort;
import br.com.personal.finance.management.security.api.MemberLoginResult;
import br.com.personal.finance.management.security.api.MemberLoginResult.Status;

/**
 * As regras de pré-cadastro do AD-4. Cada caminho decide tudo antes de gravar, então uma recusa não deixa nada para
 * trás. Não abre transação: roda na de quem chama (AD-5 do sistema).
 * <p>
 * Um {@code app_user} nunca é apagado: ao perder o membro, fica inativo, e volta a ficar ativo quando for ligado de
 * novo.
 */
@Component
class MemberAppUserRegistry implements AppUserRegistry {

	private static final Logger log = LoggerFactory.getLogger(MemberAppUserRegistry.class);

	private final AppUserRepository users;

	private final UserLoginRepository logins;

	private final MemberDirectoryPort members;

	private final CurrentUserProvider currentUsers;

	MemberAppUserRegistry(AppUserRepository users, UserLoginRepository logins, MemberDirectoryPort members,
			CurrentUserProvider currentUsers) {
		this.users = users;
		this.logins = logins;
		this.members = members;
		this.currentUsers = currentUsers;
	}

	@Override
	public Map<Long, String> activeLogins() {
		return this.users.findByActiveTrueAndMemberIdIsNotNull()
			.stream()
			.collect(Collectors.toUnmodifiableMap(AppUser::getMemberId, AppUser::getUsername));
	}

	@Override
	public MemberLoginResult changeLogin(Long memberId, String username) {
		String wanted = username.toLowerCase(Locale.ROOT);
		Optional<AppUser> current = this.users.findByMemberId(memberId);
		return wanted.isEmpty() ? retire(current) : assign(memberId, wanted, current);
	}

	private MemberLoginResult retire(Optional<AppUser> current) {
		if (current.isEmpty()) {
			return applied();
		}
		AppUser user = current.get();
		if (this.currentUsers.currentUser().map(CurrentUser::appUserId).filter(user.getId()::equals).isPresent()) {
			return refused(Status.OWN_LOGIN);
		}
		user.deactivate();
		if (!hasEntered(user)) {
			// Quem nunca entrou não prende o membro: outro username pode ser informado depois.
			user.unlinkMember();
		}
		log.info("Acesso ao app retirado do usuário '{}'", user.getUsername());
		return applied();
	}

	private MemberLoginResult assign(Long memberId, String username, Optional<AppUser> current) {
		if (!this.members.findMember(memberId).map(DirectoryMember::person).orElse(false)) {
			return refused(Status.NOT_A_PERSON);
		}
		if (current.filter(user -> user.getUsername().equalsIgnoreCase(username)).isPresent()) {
			AppUser same = current.get();
			if (same.isActive()) {
				return applied();
			}
			same.activate();
			return granted(username);
		}
		// A collation do MySQL ignora acentos: a busca pode devolver o próprio app_user do membro, que então é renomeado.
		Optional<AppUser> target = this.users.findByUsername(username)
			.filter(found -> current.filter(user -> user.getId().equals(found.getId())).isEmpty());
		if (target.map(AppUser::getMemberId).filter(other -> !other.equals(memberId)).isPresent()) {
			return refused(Status.OTHER_MEMBER);
		}
		if (current.isPresent()) {
			AppUser old = current.get();
			if (hasEntered(old)) {
				return new MemberLoginResult(Status.LOCKED, old.getUsername());
			}
			if (target.isEmpty()) {
				old.rename(username);
				old.activate();
				return granted(username);
			}
			old.deactivate();
			old.unlinkMember();
			// O membro é único em app_user: o antigo precisa soltar antes de o novo ligar.
			this.users.saveAndFlush(old);
		}
		if (target.isPresent()) {
			target.get().linkTo(memberId);
		}
		else {
			this.users.save(new AppUser(username, memberId));
		}
		return granted(username);
	}

	private static MemberLoginResult granted(String username) {
		log.info("Acesso ao app liberado para o usuário '{}'", username);
		return applied();
	}

	private boolean hasEntered(AppUser user) {
		return this.logins.existsByAppUserId(user.getId());
	}

	private static MemberLoginResult applied() {
		return new MemberLoginResult(Status.APPLIED, null);
	}

	private static MemberLoginResult refused(Status status) {
		return new MemberLoginResult(status, null);
	}

}
