package br.com.personal.finance.management.accounts.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.personal.finance.management.accounts.api.AccountChange;
import br.com.personal.finance.management.accounts.api.AccountChangeGuardPort;
import br.com.personal.finance.management.accounts.api.AccountType;
import br.com.personal.finance.management.accounts.api.FileType;
import br.com.personal.finance.management.accounts.api.ImportFormat;
import br.com.personal.finance.management.accounts.application.AccountRejectedException.Reason;
import br.com.personal.finance.management.accounts.domain.Account;
import br.com.personal.finance.management.accounts.domain.AccountRepository;
import br.com.personal.finance.management.accounts.domain.Card;
import br.com.personal.finance.management.household.api.MemberLookup;

/**
 * Cadastro de contas, com os formatos e os cartões delas. Tudo é conferido antes da primeira mudança na entidade:
 * uma consulta no meio faria o flush do que ainda não passou pelas regras.
 */
@Service
public class AccountService {

	private final AccountRepository accounts;

	private final MemberLookup members;

	private final List<AccountChangeGuardPort> guards;

	private final EntityManager entityManager;

	AccountService(AccountRepository accounts, MemberLookup members, List<AccountChangeGuardPort> guards,
			EntityManager entityManager) {
		this.accounts = accounts;
		this.members = members;
		this.guards = guards;
		this.entityManager = entityManager;
	}

	/** @param active nulo traz todas; os seletores pedem só as ativas (AD-6 do sistema) */
	@Transactional(readOnly = true)
	public List<AccountView> list(Boolean active) {
		return this.accounts.findByName(active).stream().map(AccountService::view).toList();
	}

	@Transactional(readOnly = true)
	public AccountView get(Long id) {
		return view(find(id));
	}

	/** Toda conta nasce ativa. */
	@Transactional
	public AccountView create(AccountData data) {
		if (this.accounts.existsByName(data.name())) {
			throw nameTaken();
		}
		check(data.type(), data);
		Account account = new Account(data.name(), data.type());
		checkOpeningDate(account, data);
		apply(account, data);
		if (data.importFormats() != null) {
			account.acceptFormats(data.importFormats());
		}
		if (data.cards() != null) {
			data.cards().forEach(card -> add(account, card));
		}
		return view(this.accounts.saveAndFlush(account));
	}

	/** @param version a que o usuário viu; outra é conflito (AD-17 do sistema) */
	@Transactional
	public AccountView update(Long id, long version, AccountData data) {
		Account account = find(id);
		if (account.getVersion() != version) {
			throw new ObjectOptimisticLockingFailureException(Account.class, id);
		}
		if (data.type() != null && data.type() != account.getType()) {
			throw new AccountRejectedException(Reason.TYPE_CHANGE, "O tipo da conta não muda depois de criada.");
		}
		if (data.name() != null && this.accounts.existsByNameAndIdNot(data.name(), id)) {
			throw nameTaken();
		}
		check(account.getType(), data);
		checkCardIds(account, data.cards());
		checkOpeningDate(account, data);
		askGuards(account, data);
		// Mudança só nos formatos ou nos cartões também muda a versão da conta.
		this.entityManager.lock(account, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
		if (data.name() != null) {
			account.rename(data.name());
		}
		apply(account, data);
		replaceFormats(account, data.importFormats());
		replaceCards(account, data.cards());
		this.accounts.flush();
		return view(account);
	}

	/** As regras que dependem só do tipo da conta e do que veio no pedido. */
	private void check(AccountType type, AccountData data) {
		if (type != AccountType.CREDIT_CARD && (filled(data.closingDay()) || filled(data.dueDay())
				|| filled(data.creditLimit()) || filled(data.paymentAccountId())
				|| data.cards() != null && !data.cards().isEmpty())) {
			throw new AccountRejectedException(Reason.CARD_ONLY_FIELD,
					"Fechamento, vencimento, limite, conta pagadora e cartões são só de cartão de crédito.");
		}
		if (type != AccountType.INVESTMENT && Boolean.TRUE.equals(data.emergencyReserve())) {
			throw new AccountRejectedException(Reason.RESERVE_OUTSIDE_INVESTMENT,
					"Só uma aplicação pode ser reserva de emergência.");
		}
		if (type == AccountType.CREDIT_CARD && data.externalRef() != null && text(data.externalRef()) != null) {
			throw new AccountRejectedException(Reason.REFERENCE_ON_CARD,
					"Cartão não tem agência e conta: ele é conferido pelos finais.");
		}
		checkFormats(type, data.importFormats());
		if (filled(data.holderMemberId())) {
			checkMember(data.holderMemberId().value());
		}
		if (filled(data.paymentAccountId())) {
			checkPaymentAccount(data.paymentAccountId().value());
		}
		checkCards(data.cards());
	}

	/**
	 * Saldo diferente de zero pede a data dele, contando o que já está gravado: sem a data, a primeira importação o
	 * sobrescreveria (AD-24 de importação).
	 */
	private static void checkOpeningDate(Account account, AccountData data) {
		BigDecimal balance = data.openingBalance() != null ? data.openingBalance() : account.getOpeningBalance();
		LocalDate date = data.openingBalanceDate() != null ? data.openingBalanceDate().value()
				: account.getOpeningBalanceDate();
		if (balance.signum() != 0 && date == null) {
			throw new AccountRejectedException(Reason.OPENING_BALANCE_WITHOUT_DATE, "Informe a data do saldo inicial.");
		}
	}

	private static void checkFormats(AccountType type, Set<ImportFormat> formats) {
		if (formats == null) {
			return;
		}
		Set<FileType> fileTypes = EnumSet.noneOf(FileType.class);
		for (ImportFormat format : formats) {
			if (format.accountType() != type) {
				throw new AccountRejectedException(Reason.FORMAT_OF_ANOTHER_TYPE,
						"Esse formato de importação não é deste tipo de conta.");
			}
			if (!fileTypes.add(format.fileType())) {
				throw new AccountRejectedException(Reason.FILE_TYPE_REPEATED,
						"A conta aceita no máximo um formato por tipo de arquivo.");
			}
		}
	}

	private void checkMember(Long memberId) {
		if (!this.members.exists(memberId)) {
			throw new AccountRejectedException(Reason.MEMBER_NOT_FOUND, "Membro não encontrado.");
		}
	}

	private void checkPaymentAccount(Long paymentAccountId) {
		Account payment = this.accounts.findById(paymentAccountId)
			.orElseThrow(() -> new AccountRejectedException(Reason.PAYMENT_ACCOUNT_NOT_FOUND,
					"Conta pagadora não encontrada."));
		if (payment.getType() != AccountType.CHECKING) {
			throw new AccountRejectedException(Reason.PAYMENT_ACCOUNT_NOT_CHECKING,
					"Só uma conta corrente pode pagar a fatura.");
		}
	}

	private void checkCards(List<CardData> cards) {
		if (cards == null) {
			return;
		}
		Set<String> digits = new HashSet<>();
		for (CardData card : cards) {
			if (!digits.add(card.lastDigits())) {
				throw new AccountRejectedException(Reason.CARD_DIGITS_REPEATED,
						"Há dois cartões com o final %s nesta conta.".formatted(card.lastDigits()));
			}
			if (card.memberId() != null) {
				checkMember(card.memberId());
			}
		}
	}

	/** Todo {@code id} do pedido é de um cartão desta conta, e uma vez só. */
	private static void checkCardIds(Account account, List<CardData> cards) {
		if (cards == null) {
			return;
		}
		Set<Long> own = account.getCards().stream().map(Card::getId).collect(Collectors.toSet());
		for (CardData card : cards) {
			if (card.id() != null && !own.remove(card.id())) {
				throw new AccountRejectedException(Reason.CARD_NOT_FOUND, "Cartão não encontrado nesta conta.");
			}
		}
	}

	private void askGuards(Account account, AccountData data) {
		Set<ImportFormat> before = account.formats();
		Set<ImportFormat> after = data.importFormats() == null ? before : data.importFormats();
		boolean openingChanged = data.openingBalance() != null
				&& data.openingBalance().compareTo(account.getOpeningBalance()) != 0
				|| data.openingBalanceDate() != null
						&& !Objects.equals(data.openingBalanceDate().value(), account.getOpeningBalanceDate());
		if (before.equals(after) && !openingChanged) {
			return;
		}
		AccountChange change = new AccountChange(account.getId(), Set.copyOf(before), Set.copyOf(after),
				openingChanged);
		for (AccountChangeGuardPort guard : this.guards) {
			guard.refusal(change).ifPresent(reason -> {
				throw new AccountRejectedException(Reason.GUARD_REFUSED, reason);
			});
		}
	}

	private static void apply(Account account, AccountData data) {
		if (data.institution() != null) {
			account.setInstitution(text(data.institution()));
		}
		if (data.externalRef() != null) {
			account.setExternalRef(text(data.externalRef()));
		}
		set(data.holderMemberId(), account::setHolderMemberId);
		if (data.openingBalance() != null) {
			account.setOpeningBalance(data.openingBalance());
		}
		set(data.openingBalanceDate(), account::setOpeningBalanceDate);
		if (data.emergencyReserve() != null) {
			account.setEmergencyReserve(data.emergencyReserve());
		}
		set(data.closingDay(), account::setClosingDay);
		set(data.dueDay(), account::setDueDay);
		set(data.creditLimit(), account::setCreditLimit);
		set(data.paymentAccountId(), account::setPaymentAccountId);
		if (data.active() != null) {
			account.setActive(data.active());
		}
	}

	/** As saídas vão ao banco antes das entradas: a UK por tipo de arquivo não aceita as duas juntas. */
	private void replaceFormats(Account account, Set<ImportFormat> formats) {
		if (formats == null) {
			return;
		}
		account.keepOnlyFormats(formats);
		this.accounts.flush();
		account.acceptFormats(formats);
	}

	/**
	 * Apaga, depois troca os finais e só então cria, por causa da UK de finais. Quem muda de final passa antes por um
	 * valor provisório, para dois cartões poderem trocar de final entre si.
	 */
	private void replaceCards(Account account, List<CardData> cards) {
		if (cards == null) {
			return;
		}
		account.keepOnlyCards(cards.stream().map(CardData::id).filter(Objects::nonNull).collect(Collectors.toSet()));
		this.accounts.flush();
		Map<Long, Card> current = account.getCards()
			.stream()
			.collect(Collectors.toMap(Card::getId, Function.identity()));
		List<CardData> renumbered = new ArrayList<>();
		for (CardData data : cards) {
			if (data.id() == null) {
				continue;
			}
			Card card = current.get(data.id());
			card.describe(data.memberId(), data.label());
			if (!card.getLastDigits().equals(data.lastDigits())) {
				card.changeLastDigits("#" + renumbered.size());
				renumbered.add(data);
			}
		}
		this.accounts.flush();
		renumbered.forEach(data -> current.get(data.id()).changeLastDigits(data.lastDigits()));
		this.accounts.flush();
		cards.stream().filter(data -> data.id() == null).forEach(data -> add(account, data));
	}

	private static void add(Account account, CardData card) {
		account.addCard(card.lastDigits(), card.memberId(), card.label());
	}

	private Account find(Long id) {
		return this.accounts.findById(id)
			.orElseThrow(() -> new AccountRejectedException(Reason.NOT_FOUND, "Conta não encontrada."));
	}

	private static boolean filled(Patch<?> patch) {
		return patch != null && patch.value() != null;
	}

	private static <T> void set(Patch<T> patch, Consumer<T> setter) {
		if (patch != null) {
			setter.accept(patch.value());
		}
	}

	/** Sem espaços nas pontas; vazio é nenhum. */
	private static String text(Patch<String> patch) {
		String value = patch.value() == null ? "" : patch.value().strip();
		return value.isEmpty() ? null : value;
	}

	private static AccountView view(Account account) {
		return new AccountView(account.getId(), account.getName(), account.getType(), account.getInstitution(),
				account.getHolderMemberId(), account.getExternalRef(), account.getOpeningBalance(),
				account.getOpeningBalanceDate(), account.isEmergencyReserve(), account.getClosingDay(),
				account.getDueDay(), account.getCreditLimit(), account.getPaymentAccountId(),
				List.copyOf(account.formats()),
				account.getCards()
					.stream()
					.map(card -> new AccountView.CardView(card.getId(), card.getLastDigits(), card.getMemberId(),
							card.getLabel()))
					.toList(),
				account.isActive(), account.getVersion());
	}

	private static AccountRejectedException nameTaken() {
		return new AccountRejectedException(Reason.NAME_TAKEN, "Já existe uma conta com esse nome.");
	}

}
