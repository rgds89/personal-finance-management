import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/api/api_failure.dart';
import '../../core/data/accounts_providers.dart';
import '../../core/data/members_providers.dart';
import '../../core/format/date_formatter.dart';
import '../../core/money/money.dart';
import '../../core/theme/tokens.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';
import 'account_labels.dart';
import 'form_fields.dart';

/// O `type` da gravação que chegou depois de outra (AD-17).
const _conflict = 'urn:pfm:conflito';

/// "Ninguém" e "Nenhuma" nos seletores. Os ids da API começam em 1.
const _none = 0;

const _invalidAmount = 'Informe um valor como 1.234,56.';

/// O formulário de [account], ou de uma conta nova.
Future<void> showAccountDialog(BuildContext context, {Account? account}) =>
    showDialog<void>(
      context: context,
      builder: (context) => _AccountDialog(account),
    );

/// Um cartão no formulário.
class _CardForm {
  _CardForm([AccountCard? card])
    : id = card?.id,
      memberId = card?.memberId ?? _none,
      digits = TextEditingController(text: card?.lastDigits),
      label = TextEditingController(text: card?.label);

  final int? id;
  int memberId;
  final TextEditingController digits;
  final TextEditingController label;

  Map<String, Object?> toJson() => {
    'id': ?id,
    'lastDigits': digits.text,
    'memberId': memberId == _none ? null : memberId,
    'label': label.text.trim().isEmpty ? null : label.text.trim(),
  };

  void dispose() {
    digits.dispose();
    label.dispose();
  }
}

Map<String, Object?> _cardJson(AccountCard card) => {
  'id': card.id,
  'lastDigits': card.lastDigits,
  'memberId': card.memberId,
  'label': card.label,
};

class _AccountDialog extends ConsumerStatefulWidget {
  const _AccountDialog(this.account);

  final Account? account;

  @override
  ConsumerState<_AccountDialog> createState() => _AccountDialogState();
}

class _AccountDialogState extends ConsumerState<_AccountDialog> {
  /// A conta como o servidor a tem; muda no "Recarregar".
  Account? _account;

  final _name = TextEditingController();
  final _institution = TextEditingController();
  final _reference = TextEditingController();
  final _opening = TextEditingController();
  final _openingDate = TextEditingController();
  final _closingDay = TextEditingController();
  final _dueDay = TextEditingController();
  final _limit = TextEditingController();
  List<_CardForm> _cards = [];

  /// Os cartões que já saíram do formulário, descartados junto com ele.
  final _removed = <_CardForm>[];
  AccountType _type = AccountType.checking;
  Set<ImportFormat> _formats = {};
  int _holderId = _none;
  int _paymentId = _none;
  bool _reserve = false;
  bool _active = true;
  bool _saving = false;
  Object? _error;

  /// Erros que o próprio formulário vê antes de enviar.
  Map<String, String> _invalid = {};

  /// Muda no "Recarregar", para os campos recomeçarem do que veio.
  int _generation = 0;

  @override
  void initState() {
    super.initState();
    _load(widget.account);
  }

  void _load(Account? account) {
    _account = account;
    _type = account?.type ?? _type;
    _name.text = account?.name ?? '';
    _institution.text = account?.institution ?? '';
    _reference.text = account?.externalRef ?? '';
    _opening.text = account == null || account.openingBalance.isZero
        ? ''
        : _amountText(account.openingBalance);
    _openingDate.text = switch (account?.openingBalanceDate) {
      final String date => formatDate(date),
      _ => '',
    };
    _closingDay.text = account?.closingDay?.toString() ?? '';
    _dueDay.text = account?.dueDay?.toString() ?? '';
    _limit.text = switch (account?.creditLimit) {
      final Money limit => _amountText(limit),
      _ => '',
    };
    _removed.addAll(_cards);
    _cards = [
      for (final card in account?.cards ?? const <AccountCard>[])
        _CardForm(card),
    ];
    _formats = {...?account?.formats};
    _holderId = account?.holderMemberId ?? _none;
    _paymentId = account?.paymentAccountId ?? _none;
    _reserve = account?.emergencyReserve ?? false;
    _active = account?.active ?? true;
  }

  /// O valor como se digita: `-1234,56`.
  static String _amountText(Money value) =>
      value.toApiString().replaceAll('.', ',');

  @override
  void dispose() {
    for (final controller in [
      _name,
      _institution,
      _reference,
      _opening,
      _openingDate,
      _closingDay,
      _dueDay,
      _limit,
    ]) {
      controller.dispose();
    }
    for (final card in [..._cards, ..._removed]) {
      card.dispose();
    }
    super.dispose();
  }

  bool get _isCard => _type == AccountType.creditCard;

  bool get _hasReference =>
      _type == AccountType.checking || _type == AccountType.investment;

  Map<String, String> _validate() {
    final opening = _opening.text.trim();
    final date = _openingDate.text.trim();
    final limit = _limit.text.trim();
    final parsedLimit = Money.tryParseInput(limit);
    return {
      if (opening.isNotEmpty && Money.tryParseInput(opening) == null)
        'openingBalance': _invalidAmount,
      if (date.isNotEmpty && tryParseDateInput(date) == null)
        'openingBalanceDate': 'Use uma data como 31/12/2026.',
      // Sem a data, a primeira importação sobrescreveria o saldo.
      if (date.isEmpty && !(Money.tryParseInput(opening)?.isZero ?? true))
        'openingBalanceDate': 'Informe a data do saldo inicial.',
      if (_isCard &&
          limit.isNotEmpty &&
          (parsedLimit == null || parsedLimit.isNegative))
        'creditLimit': _invalidAmount,
    };
  }

  /// A conta nova inteira, ou a versão e só o que mudou.
  Map<String, Object?> _body() {
    final old = _account;
    final body = <String, Object?>{};

    // Na conta nova vai o que foi preenchido; na antiga, o que mudou, com
    // `null` para o que foi apagado.
    void put(String field, Object? value, Object? before) {
      if (old == null ? value != null : value != before) body[field] = value;
    }

    String? text(TextEditingController controller) {
      final value = controller.text.trim();
      return value.isEmpty ? null : value;
    }

    put('name', _name.text.trim(), old?.name);
    if (old == null) body['type'] = _type.wire;
    if (_type != AccountType.cash) {
      put('institution', text(_institution), old?.institution);
    }
    put(
      'holderMemberId',
      _holderId == _none ? null : _holderId,
      old?.holderMemberId,
    );
    if (_hasReference) put('externalRef', text(_reference), old?.externalRef);

    final opening = Money.tryParseInput(_opening.text) ?? Money.zero;
    if (opening != (old?.openingBalance ?? Money.zero)) {
      body['openingBalance'] = opening.toApiString();
    }
    put(
      'openingBalanceDate',
      tryParseDateInput(_openingDate.text),
      old?.openingBalanceDate,
    );
    if (_type == AccountType.investment) {
      put('emergencyReserve', _reserve, old?.emergencyReserve);
    }
    if (_isCard) {
      put('closingDay', int.tryParse(_closingDay.text), old?.closingDay);
      put('dueDay', int.tryParse(_dueDay.text), old?.dueDay);
      put(
        'creditLimit',
        Money.tryParseInput(_limit.text)?.toApiString(),
        old?.creditLimit?.toApiString(),
      );
      put(
        'paymentAccountId',
        _paymentId == _none ? null : _paymentId,
        old?.paymentAccountId,
      );
      final cards = [for (final card in _cards) card.toJson()];
      final before = [
        for (final card in old?.cards ?? const <AccountCard>[]) _cardJson(card),
      ];
      if (old == null ? cards.isNotEmpty : !_sameCards(cards, before)) {
        body['cards'] = cards;
      }
    }
    if (old == null ? _formats.isNotEmpty : !setEquals(_formats, old.formats)) {
      body['importFormats'] = [for (final format in _formats) format.wire];
    }
    if (old != null) {
      put('active', _active, old.active);
      if (body.isNotEmpty) body['version'] = old.version;
    }
    return body;
  }

  static bool _sameCards(
    List<Map<String, Object?>> a,
    List<Map<String, Object?>> b,
  ) =>
      a.length == b.length &&
      [for (var i = 0; i < a.length; i++) i]
          .every((i) => mapEquals(a[i], b[i]));

  Future<void> _save() async {
    if (_saving) return;
    final invalid = _validate();
    if (invalid.isNotEmpty) {
      setState(() {
        _invalid = invalid;
        _error = null;
      });
      return;
    }
    final body = _body();
    final navigator = Navigator.of(context);
    if (body.isEmpty) {
      navigator.pop();
      return;
    }
    final messenger = ScaffoldMessenger.of(context);
    final container = ProviderScope.containerOf(context);
    setState(() {
      _saving = true;
      _error = null;
      _invalid = {};
    });
    try {
      await saveAccount(container, id: _account?.id, body: body);
    } on Unauthenticated {
      // A página já está saindo para o login.
      return;
    } catch (error) {
      _fail(error);
      return;
    }
    if (mounted) navigator.pop();
    messenger.showSnackBar(const SnackBar(content: Text('Conta salva.')));
  }

  /// Relê a conta e recomeça o formulário do que está no servidor.
  Future<void> _reload() async {
    if (_saving) return;
    final id = _account!.id;
    final container = ProviderScope.containerOf(context);
    setState(() => _saving = true);
    try {
      final accounts = await container.refresh(accountsProvider.future);
      final fresh = accounts.firstWhere((account) => account.id == id);
      if (!mounted) return;
      setState(() {
        _load(fresh);
        _generation++;
        _saving = false;
        _error = null;
      });
    } on Unauthenticated {
      return;
    } catch (error) {
      _fail(error);
    }
  }

  void _fail(Object error) {
    if (!mounted) return;
    setState(() {
      _saving = false;
      _error = error;
    });
  }

  /// O que o formulário ou a validação do backend diz do campo.
  String? _fieldError(String field) =>
      _invalid[field] ??
      switch (_error) {
        ApiFailure(:final errors) =>
          errors.where((error) => error.field == field).firstOrNull?.message,
        _ => null,
      };

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final members = ref.watch(membersProvider).value ?? const <Member>[];
    final accounts = ref.watch(accountsProvider).value ?? const <Account>[];
    final conflict = switch (_error) {
      ApiFailure(type: _conflict) => _account != null,
      _ => false,
    };

    return PopScope(
      canPop: !_saving,
      child: AlertDialog(
        title: Text(_account == null ? 'Nova conta' : 'Editar conta'),
        scrollable: true,
        content: ConstrainedBox(
          constraints: const BoxConstraints(
            minWidth: AppSizes.dialogMinWidth,
            maxWidth: AppSizes.dialogMaxWidth,
          ),
          child: Column(
            key: ValueKey(_generation),
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: AppSizes.gap,
            children: [
              _field('Nome', 'name', _name, autofocus: true),
              Labeled(
                'Tipo',
                FocusRing(
                  child: DropdownButtonFormField<AccountType>(
                    key: const Key('account-type'),
                    initialValue: _type,
                    isExpanded: true,
                    decoration: dialogDecoration(
                      helper: _account == null
                          ? null
                          : 'O tipo não muda depois de criada.',
                      error: _fieldError('type'),
                    ),
                    items: [
                      for (final type in AccountType.values)
                        DropdownMenuItem(value: type, child: Text(type.label)),
                    ],
                    onChanged: _account != null
                        ? null
                        : (type) => setState(() {
                            _type = type!;
                            // Formato de outro tipo não acompanha a troca.
                            _formats.removeWhere((f) => f.accountType != type);
                          }),
                  ),
                ),
              ),
              if (_type != AccountType.cash)
                _field('Instituição', 'institution', _institution),
              _memberPicker(
                'Titular',
                const Key('account-holder'),
                _holderId,
                members,
                (id) => _holderId = id,
                error: _fieldError('holderMemberId'),
              ),
              if (_hasReference)
                _field(
                  'Agência e conta',
                  'externalRef',
                  _reference,
                  helper: 'Como o extrato imprime.',
                ),
              if (_type == AccountType.checking)
                Column(
                  children: [
                    for (final format in ImportFormat.values)
                      if (format.accountType == _type)
                        FocusRing(
                          child: CheckboxListTile(
                            title: Text(format.label),
                            contentPadding: EdgeInsets.zero,
                            value: _formats.contains(format),
                            onChanged: (checked) => setState(
                              () => checked!
                                  ? _formats.add(format)
                                  : _formats.remove(format),
                            ),
                          ),
                        ),
                  ],
                ),
              if (_isCard) _cardFormat(),
              _field(
                'Saldo inicial',
                'openingBalance',
                _opening,
                helper: 'Com sinal de menos quando é dívida.',
                prefix: 'R\$ ',
              ),
              _field(
                'Data do saldo inicial',
                'openingBalanceDate',
                _openingDate,
                helper: 'dd/mm/aaaa',
              ),
              if (_type == AccountType.investment)
                FocusRing(
                  child: SwitchListTile(
                    title: const Text('Reserva de emergência'),
                    contentPadding: EdgeInsets.zero,
                    value: _reserve,
                    onChanged: (value) => setState(() => _reserve = value),
                  ),
                ),
              if (_isCard) ..._cardAccountFields(members, accounts),
              if (_account != null)
                FocusRing(
                  child: SwitchListTile(
                    title: const Text('Ativa'),
                    contentPadding: EdgeInsets.zero,
                    value: _active,
                    onChanged: (active) => setState(() => _active = active),
                  ),
                ),
              if (_error case final error?)
                Semantics(
                  liveRegion: true,
                  child: Text(
                    apiErrorMessage(error),
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.error,
                    ),
                  ),
                ),
              if (conflict)
                Align(
                  alignment: Alignment.centerLeft,
                  child: FocusRing(
                    child: OutlinedButton(
                      onPressed: _saving ? null : _reload,
                      child: const Text('Recarregar'),
                    ),
                  ),
                ),
            ],
          ),
        ),
        actions: [
          FocusRing(
            child: TextButton(
              onPressed: _saving ? null : () => Navigator.of(context).pop(),
              child: const Text('Cancelar'),
            ),
          ),
          FocusRing(
            child: FilledButton(
              onPressed: _saving ? null : _save,
              child: const Text('Salvar'),
            ),
          ),
        ],
      ),
    );
  }

  Widget _field(
    String label,
    String field,
    TextEditingController controller, {
    Key? key,
    String? helper,
    String? prefix,
    int? digits,
    bool autofocus = false,
  }) => Labeled(
    label,
    TextField(
      key: key ?? Key('account-$field'),
      controller: controller,
      autofocus: autofocus,
      keyboardType: digits == null ? null : TextInputType.number,
      inputFormatters: [
        if (digits != null) ...[
          FilteringTextInputFormatter.digitsOnly,
          LengthLimitingTextInputFormatter(digits),
        ],
      ],
      decoration: dialogDecoration(
        helper: helper,
        error: _fieldError(field),
      ).copyWith(prefixText: prefix),
      onSubmitted: (_) => _save(),
    ),
  );

  /// Um seletor de membro: os ativos e, se for outro, o já gravado.
  Widget _memberPicker(
    String label,
    Key key,
    int selected,
    List<Member> members,
    ValueChanged<int> onChanged, {
    String? error,
  }) => _picker(
    label,
    key,
    selected,
    none: 'Ninguém',
    options: {
      for (final member in members)
        if (member.active || member.id == selected) member.id: member.name,
    },
    onChanged: onChanged,
    error: error,
  );

  Widget _picker(
    String label,
    Key key,
    int selected, {
    required String none,
    required Map<int, String> options,
    required ValueChanged<int> onChanged,
    String? error,
  }) => Labeled(
    label,
    FocusRing(
      child: DropdownButtonFormField<int>(
        key: key,
        initialValue: selected,
        isExpanded: true,
        decoration: dialogDecoration(error: error),
        items: [
          DropdownMenuItem(value: _none, child: Text(none)),
          // Enquanto a lista não chega, o gravado ainda precisa de um item.
          if (selected != _none && !options.containsKey(selected))
            DropdownMenuItem(value: selected, child: const Text('Carregando…')),
          for (final MapEntry(:key, :value) in options.entries)
            DropdownMenuItem(value: key, child: Text(value)),
        ],
        onChanged: (value) => setState(() => onChanged(value!)),
      ),
    ),
  );

  Widget _cardFormat() => Labeled(
    'Formato da fatura',
    FocusRing(
      child: DropdownButtonFormField<String>(
        key: const Key('account-format'),
        initialValue: _formats.firstOrNull?.wire ?? '',
        isExpanded: true,
        decoration: dialogDecoration(error: _fieldError('importFormats')),
        items: [
          const DropdownMenuItem(value: '', child: Text('Nenhum')),
          for (final format in ImportFormat.values)
            if (format.accountType == AccountType.creditCard)
              DropdownMenuItem(value: format.wire, child: Text(format.label)),
        ],
        onChanged: (wire) => setState(
          () => _formats = {
            for (final format in ImportFormat.values)
              if (format.wire == wire) format,
          },
        ),
      ),
    ),
  );

  List<Widget> _cardAccountFields(
    List<Member> members,
    List<Account> accounts,
  ) => [
    _field('Dia de fechamento', 'closingDay', _closingDay, digits: 2),
    _field('Dia de vencimento', 'dueDay', _dueDay, digits: 2),
    _field('Limite', 'creditLimit', _limit, prefix: 'R\$ '),
    _picker(
      'Conta que paga a fatura',
      const Key('account-payment'),
      _paymentId,
      none: 'Nenhuma',
      options: {
        for (final account in accounts)
          if (account.type == AccountType.checking &&
              (account.active || account.id == _paymentId))
            account.id: account.name,
      },
      onChanged: (id) => _paymentId = id,
      error: _fieldError('paymentAccountId'),
    ),
    for (final (index, card) in _cards.indexed)
      Column(
        key: ObjectKey(card),
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: AppSizes.gapSmall,
        children: [
          const Divider(height: 1),
          Row(
            children: [
              Expanded(
                child: Semantics(
                  header: true,
                  child: Text(
                    'Cartão ${index + 1}',
                    style: Theme.of(context).textTheme.titleSmall,
                  ),
                ),
              ),
              FocusRing(
                child: IconButton(
                  tooltip: 'Remover cartão ${index + 1}',
                  icon: const Icon(Icons.delete_outline),
                  onPressed: () => setState(() {
                    _removed.add(_cards.removeAt(index));
                    // Os erros por posição já não valem.
                    _error = null;
                  }),
                ),
              ),
            ],
          ),
          _field(
            'Quatro últimos dígitos',
            'cards[$index].lastDigits',
            card.digits,
            key: Key('card-digits-$index'),
            digits: 4,
          ),
          _memberPicker(
            'Portador',
            Key('card-member-$index'),
            card.memberId,
            members,
            (id) => card.memberId = id,
          ),
          _field(
            'Apelido',
            'cards[$index].label',
            card.label,
            key: Key('card-label-$index'),
          ),
        ],
      ),
    Align(
      alignment: Alignment.centerLeft,
      child: FocusRing(
        child: OutlinedButton(
          onPressed: () => setState(() => _cards.add(_CardForm())),
          child: const Text('+ Cartão'),
        ),
      ),
    ),
  ];
}
