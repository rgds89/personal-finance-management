import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/api/api_failure.dart';
import '../../core/data/members_providers.dart';
import '../../core/theme/tokens.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';

/// Como a tela chama cada tipo.
extension MemberTypeLabel on MemberType {
  String get label => switch (this) {
    MemberType.person => 'Pessoa',
    MemberType.household => 'Casa',
  };
}

/// O formulário de [member], ou de um membro novo.
Future<void> showMemberDialog(BuildContext context, {Member? member}) =>
    showDialog<void>(
      context: context,
      builder: (context) => _MemberDialog(member),
    );

class _MemberDialog extends StatefulWidget {
  const _MemberDialog(this.member);

  final Member? member;

  @override
  State<_MemberDialog> createState() => _MemberDialogState();
}

class _MemberDialogState extends State<_MemberDialog> {
  late final _name = TextEditingController(text: widget.member?.name);
  late final _order = TextEditingController(
    text: widget.member?.sortOrder?.toString(),
  );
  late final _login = TextEditingController(text: widget.member?.login);
  late MemberType _type = widget.member?.type ?? MemberType.person;
  late bool _active = widget.member?.active ?? true;
  bool _saving = false;
  Object? _error;

  /// Casa não tem login; quem tem um precisa do campo para retirá-lo.
  bool get _showLogin =>
      _type == MemberType.person || widget.member?.login != null;

  @override
  void dispose() {
    _name.dispose();
    _order.dispose();
    _login.dispose();
    super.dispose();
  }

  /// O membro novo inteiro, ou só o que mudou.
  Map<String, Object> _body() {
    final old = widget.member;
    final name = _name.text.trim();
    final order = int.tryParse(_order.text);
    final login = _login.text.trim().toLowerCase();
    return {
      if (old == null || name != old.name) 'name': name,
      if (old == null || _type != old.type) 'type': _type.wire,
      if (order != null && order != old?.sortOrder) 'sortOrder': order,
      if (_showLogin && login != (old?.login ?? '')) 'login': login,
      if (old != null && _active != old.active) 'active': _active,
    };
  }

  Future<void> _save() async {
    if (_saving) return;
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
    });
    try {
      await saveMember(container, id: widget.member?.id, body: body);
    } on Unauthenticated {
      // A página já está saindo para o login.
      return;
    } catch (error) {
      if (mounted) {
        setState(() {
          _saving = false;
          _error = error;
        });
      }
      return;
    }
    if (mounted) navigator.pop();
    messenger.showSnackBar(
      SnackBar(
        content: Text(switch (body['login']) {
          '' =>
            'Membro salvo. O acesso foi retirado e vale a partir do próximo '
                'login.',
          final String login => 'Membro salvo. Acesso liberado para “$login”.',
          _ => 'Membro salvo.',
        }),
      ),
    );
  }

  /// A mensagem do backend para o campo, quando a validação o recusou.
  String? _fieldError(String field) => switch (_error) {
    ApiFailure(:final errors) =>
      errors.where((error) => error.field == field).firstOrNull?.message,
    _ => null,
  };

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return PopScope(
      canPop: !_saving,
      child: AlertDialog(
        title: Text(widget.member == null ? 'Novo membro' : 'Editar membro'),
        scrollable: true,
        content: ConstrainedBox(
          constraints: const BoxConstraints(
            minWidth: AppSizes.dialogMinWidth,
            maxWidth: AppSizes.dialogMaxWidth,
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: AppSizes.gap,
            children: [
              _Labeled(
                'Nome',
                TextField(
                  key: const Key('member-name'),
                  controller: _name,
                  autofocus: true,
                  decoration: _decoration(error: _fieldError('name')),
                  onSubmitted: (_) => _save(),
                ),
              ),
              _Labeled(
                'Tipo',
                FocusRing(
                  child: DropdownButtonFormField<MemberType>(
                    key: const Key('member-type'),
                    initialValue: _type,
                    decoration: _decoration(error: _fieldError('type')),
                    items: [
                      for (final type in MemberType.values)
                        DropdownMenuItem(value: type, child: Text(type.label)),
                    ],
                    onChanged: (type) => setState(() => _type = type!),
                  ),
                ),
              ),
              _Labeled(
                'Ordem',
                TextField(
                  key: const Key('member-order'),
                  controller: _order,
                  keyboardType: TextInputType.number,
                  inputFormatters: [
                    FilteringTextInputFormatter.digitsOnly,
                    LengthLimitingTextInputFormatter(4),
                  ],
                  decoration: _decoration(
                    helper: 'Vazia, o membro novo vai para o fim.',
                    error: _fieldError('sortOrder'),
                  ),
                  onSubmitted: (_) => _save(),
                ),
              ),
              if (_showLogin)
                _Labeled(
                  'Login no app',
                  TextField(
                    key: const Key('member-login'),
                    controller: _login,
                    autocorrect: false,
                    decoration: _decoration(
                      helper: 'O usuário do Keycloak. Vazio, sem acesso.',
                      error: _fieldError('login'),
                    ),
                    onSubmitted: (_) => _save(),
                  ),
                ),
              if (widget.member != null)
                FocusRing(
                  child: SwitchListTile(
                    title: const Text('Ativo'),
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

  static InputDecoration _decoration({String? helper, String? error}) =>
      InputDecoration(
        isDense: true,
        constraints: const BoxConstraints(
          minHeight: AppSizes.dialogFieldHeight,
        ),
        helperText: helper,
        errorText: error,
        errorMaxLines: 2,
      );
}

/// O rótulo acima do campo (DESIGN.md), lido junto com ele.
class _Labeled extends StatelessWidget {
  const _Labeled(this.label, this.field);

  final String label;
  final Widget field;

  @override
  Widget build(BuildContext context) => MergeSemantics(
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(label, style: Theme.of(context).textTheme.bodySmall),
        field,
      ],
    ),
  );
}
