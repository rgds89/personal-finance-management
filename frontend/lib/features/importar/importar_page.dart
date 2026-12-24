import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/accounts_providers.dart';
import '../../core/data/imports_providers.dart';
import '../../core/routing/app_route.dart';
import '../../core/theme/tokens.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';
import '../../shared/list_states.dart';
import '../../shared/page_header.dart';

/// Importar: a conta, o arquivo e, no C6, a senha; depois, o resultado.
class ImportarPage extends ConsumerStatefulWidget {
  const ImportarPage({super.key});

  @override
  ConsumerState<ImportarPage> createState() => _ImportarPageState();
}

/// O que o card "Importação recusada" mostra.
typedef _Refusal = ({
  ImportRejection rejection,
  String account,
  String file,
  TimeOfDay sentAt,
});

class _ImportarPageState extends ConsumerState<ImportarPage> {
  final _password = TextEditingController();
  int? _accountId;
  PickedFile? _file;
  bool _sending = false;
  _Refusal? _refusal;

  @override
  void dispose() {
    _password.dispose();
    super.dispose();
  }

  Future<void> _choose() async {
    try {
      final file = await ref.read(filePickerProvider)(accept: '.pdf,.ofx');
      if (mounted && file != null) setState(() => _file = file);
    } catch (error) {
      if (mounted) showApiError(context, error);
    }
  }

  Future<void> _send(Account account) async {
    final file = _file;
    if (_sending || file == null) return;
    final container = ProviderScope.containerOf(context);
    final password = _asksPassword(account) ? _password.text : '';
    final sentAt = TimeOfDay.now();
    setState(() => _sending = true);
    try {
      await sendImport(
        container,
        accountId: account.id,
        file: file,
        password: password.isEmpty ? null : password,
      );
      _done();
    } on Unauthenticated {
      // A página já está saindo para o login.
    } on ImportRejection catch (rejection) {
      _done(
        refusal: (
          rejection: rejection,
          account: account.name,
          file: file.name,
          sentAt: sentAt,
        ),
      );
    } catch (error) {
      if (!mounted) return;
      // Sem resposta da importação, o formulário fica para tentar de novo.
      setState(() => _sending = false);
      showApiError(context, error);
    }
  }

  /// Respondido o envio, o arquivo e a senha são descartados.
  void _done({_Refusal? refusal}) {
    if (!mounted) return;
    _password.clear();
    setState(() {
      _sending = false;
      _file = null;
      _refusal = refusal;
    });
  }

  static bool _asksPassword(Account account) =>
      account.formats.contains(ImportFormat.c6CardPdf);

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    spacing: AppSizes.gap,
    children: [
      PageHeader(title: AppRoute.importar.title),
      Expanded(
        child: SingleChildScrollView(
          child: switch (_refusal) {
            final refusal? => _RefusalCard(
              refusal: refusal,
              onAgain: () => setState(() => _refusal = null),
            ),
            null => switch (ref.watch(accountsProvider)) {
              // Na releitura o Riverpod mantém o erro anterior, carregando.
              AsyncError(isLoading: true) => const ListNote('Carregando…'),
              AsyncError(:final error) => ListFailure(
                message: apiErrorMessage(error),
                onRetry: () => ref.invalidate(accountsProvider),
              ),
              AsyncValue(:final value?) => _form([
                for (final account in value)
                  if (account.active) account,
              ]),
              _ => const ListNote('Carregando…'),
            },
          },
        ),
      ),
    ],
  );

  Widget _form(List<Account> accounts) {
    if (accounts.isEmpty) return const ListNote('Nenhuma conta cadastrada.');
    final account = accounts
        .where((account) => account.id == _accountId)
        .firstOrNull;
    final theme = Theme.of(context);
    return Card(
      margin: EdgeInsets.zero,
      child: Padding(
        padding: const EdgeInsets.all(AppSizes.gap),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          spacing: AppSizes.gap,
          children: [
            _labeled(
              'Conta',
              FocusRing(
                child: DropdownButtonFormField<int>(
                  key: const Key('import-account'),
                  initialValue: account?.id,
                  isExpanded: true,
                  items: [
                    for (final item in accounts)
                      DropdownMenuItem(value: item.id, child: Text(item.name)),
                  ],
                  // A senha de uma conta não serve para outra.
                  onChanged: _sending
                      ? null
                      : (id) => setState(() {
                          _accountId = id;
                          _password.clear();
                        }),
                ),
              ),
            ),
            if (account != null && _asksPassword(account))
              _labeled(
                'Senha do PDF',
                TextField(
                  key: const Key('import-password'),
                  controller: _password,
                  enabled: !_sending,
                  obscureText: true,
                  enableSuggestions: false,
                  autocorrect: false,
                  onSubmitted: (_) => _send(account),
                ),
              ),
            Wrap(
              spacing: AppSizes.gap,
              runSpacing: AppSizes.gapSmall,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                FocusRing(
                  child: OutlinedButton(
                    onPressed: _sending ? null : _choose,
                    child: const Text('Escolher arquivo'),
                  ),
                ),
                Semantics(
                  liveRegion: true,
                  child: Text(
                    _file?.name ?? 'PDF ou OFX',
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                ),
              ],
            ),
            FocusRing(
              child: FilledButton(
                onPressed: account == null || _file == null || _sending
                    ? null
                    : () => _send(account),
                child: Text(_sending ? 'Enviando…' : 'Importar'),
              ),
            ),
          ],
        ),
      ),
    );
  }

  /// O rótulo acima do campo (DESIGN.md), lido junto com ele.
  Widget _labeled(String label, Widget field) => ConstrainedBox(
    constraints: const BoxConstraints(maxWidth: AppSizes.heroColumn),
    child: MergeSemantics(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(label, style: Theme.of(context).textTheme.bodySmall),
          field,
        ],
      ),
    ),
  );
}

/// O `import-result` do DESIGN.md numa recusa: card neutro, e só o "!" leva a
/// cor de erro.
class _RefusalCard extends StatelessWidget {
  const _RefusalCard({required this.refusal, required this.onAgain});

  final _Refusal refusal;
  final VoidCallback onAgain;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final sentAt = MaterialLocalizations.of(context)
        .formatTimeOfDay(refusal.sentAt, alwaysUse24HourFormat: true);
    return Card(
      margin: EdgeInsets.zero,
      child: Padding(
        padding: const EdgeInsets.all(AppSizes.gap),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          spacing: AppSizes.gap,
          children: [
            // O resultado é anunciado inteiro quando aparece.
            Semantics(
              container: true,
              liveRegion: true,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: AppSizes.gapSmall,
                children: [
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    spacing: AppSizes.gapSmall,
                    children: [
                      ExcludeSemantics(
                        child: CircleAvatar(
                          backgroundColor: colors.error,
                          foregroundColor: colors.onError,
                          child: const Icon(Icons.priority_high),
                        ),
                      ),
                      Flexible(
                        child: Semantics(
                          header: true,
                          child: Text(
                            'Importação recusada',
                            style: theme.textTheme.titleLarge,
                          ),
                        ),
                      ),
                    ],
                  ),
                  Text(
                    '${refusal.account} · ${refusal.file} · enviada às $sentAt',
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: colors.onSurfaceVariant,
                    ),
                  ),
                  for (final reason in refusal.rejection.reasons)
                    Text(reason, style: theme.textTheme.bodyLarge),
                  Text(
                    'Nada foi importado: o painel e o fôlego continuam como '
                    'estavam.',
                    style: theme.textTheme.bodyLarge,
                  ),
                  if (refusal.rejection.batchId != null)
                    const Text('A tentativa fica no Histórico de importações.'),
                ],
              ),
            ),
            FocusRing(
              child: FilledButton(
                onPressed: onAgain,
                child: const Text('Importar outro arquivo'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
