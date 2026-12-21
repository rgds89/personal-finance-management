import 'dart:math' as math;

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/data/accounts_providers.dart';
import '../../core/data/me_providers.dart';
import '../../core/layout/window_class.dart';
import '../../core/routing/app_route.dart';
import '../../core/session/login_error.dart';
import '../../core/theme/tokens.dart';
import '../../core/theme/typography.dart';
import '../../shared/api_error.dart';
import '../../shared/focus_ring.dart';
import '../../shared/list_states.dart';
import '../../shared/page_header.dart';

/// O Início vazio da J0. Sem `account:read`, só o cabeçalho, e as contas não são
/// pedidas.
class InicioPage extends ConsumerWidget {
  const InicioPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final permissions = ref.watch(meProvider).value?.permissions ?? const {};
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: AppSizes.gap,
      children: [
        PageHeader(title: AppRoute.inicio.title),
        if (permissions.contains('account:read'))
          Expanded(
            child: _Accounts(canWrite: permissions.contains('account:write')),
          ),
      ],
    );
  }
}

/// A leitura das contas, que decide o que o vazio mostra.
class _Accounts extends ConsumerWidget {
  const _Accounts({required this.canWrite});

  final bool canWrite;

  @override
  Widget build(BuildContext context, WidgetRef ref) =>
      switch (ref.watch(accountsProvider)) {
        // Na releitura o Riverpod mantém o erro anterior, só que carregando.
        AsyncError(isLoading: true) => const ListNote('Carregando…'),
        AsyncError(:final error) => ListFailure(
          message: apiErrorMessage(error),
          onRetry: () => ref.invalidate(accountsProvider),
        ),
        AsyncValue(:final value?) => _Empty(
          hasAccount: value.any((account) => account.active),
          canWrite: canWrite,
        ),
        _ => const ListNote('Carregando…'),
      };
}

class _Empty extends StatelessWidget {
  const _Empty({required this.hasAccount, required this.canWrite});

  final bool hasAccount;

  /// Quem cadastra contas vê o checklist.
  final bool canWrite;

  @override
  Widget build(BuildContext context) => CustomScrollView(
    slivers: [
      SliverToBoxAdapter(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: AppSizes.gap,
          children: [
            // Sem contas, quem não as cadastra só pode pedir a quem cadastra.
            if (canWrite || hasAccount)
              const _Hero(
                title: 'Nenhuma importação ainda',
                message:
                    'Fôlego, resumo do mês e saldos das contas aparecem aqui '
                    'depois da primeira importação.',
              )
            else
              _Hero(
                message:
                    'As contas ainda não foram cadastradas. '
                    'Fale com o ${ownerName()}.',
              ),
            if (canWrite) _Steps(hasAccount: hasAccount),
          ],
        ),
      ),
      // A grade do Início ocupa a sobra da janela, sem criar rolagem.
      const SliverFillRemaining(hasScrollBody: false, child: _GridOutline()),
    ],
  );
}

/// O `empty-hero` do DESIGN.md.
class _Hero extends StatelessWidget {
  const _Hero({this.title, required this.message});

  final String? title;
  final String message;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = theme.colorScheme.onPrimaryContainer;
    return Semantics(
      container: true,
      explicitChildNodes: true,
      child: Material(
        color: theme.colorScheme.primaryContainer,
        elevation: AppSizes.heroElevation,
        borderRadius: BorderRadius.circular(AppRadius.md),
        child: Padding(
          padding: AppSizes.emptyHeroPadding,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            spacing: AppSizes.emptyHeroGap,
            children: [
              if (title case final title?)
                Semantics(
                  header: true,
                  child: Text(
                    title,
                    style: AppTypography.headlineVazio.copyWith(color: color),
                  ),
                ),
              Text(
                message,
                style: theme.textTheme.bodyLarge?.copyWith(color: color),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// O checklist: lado a lado, ligados por uma seta; empilhados na janela
/// compacta ou quando o menu aberto deixa pouca largura.
class _Steps extends StatelessWidget {
  const _Steps({required this.hasAccount});

  final bool hasAccount;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) => _build(
      context,
      stacked:
          WindowClass.of(context) == WindowClass.compact ||
          constraints.maxWidth < AppSizes.stepsRowMinWidth,
    ),
  );

  Widget _build(BuildContext context, {required bool stacked}) {
    void register() => context.go(AppRoute.cadastros.path);
    const registerLabel = Text(
      'Cadastrar contas e cartões',
      textAlign: TextAlign.center,
    );

    final first = _StepCard(
      number: 1,
      state: hasAccount ? _StepState.done : _StepState.available,
      title: 'Cadastrar contas e cartões',
      help: 'Conta corrente e cartões de cada banco.',
      // Feito o passo, o botão continua, para cadastrar o resto.
      action: FocusRing(
        child: hasAccount
            ? OutlinedButton(onPressed: register, child: registerLabel)
            : FilledButton(onPressed: register, child: registerLabel),
      ),
    );
    final second = _StepCard(
      number: 2,
      state: hasAccount ? _StepState.available : _StepState.unavailable,
      title: 'Importar',
      // Com conta, só o destaque: a tela Importar ainda não existe.
      help: hasAccount ? null : 'Disponível depois do passo 1.',
    );
    // A seta só liga os cards à vista: o leitor de tela não a lê.
    final arrow = Icon(
      stacked ? Icons.arrow_downward : Icons.arrow_forward,
      size: AppSizes.stepArrow,
      color: Theme.of(context).colorScheme.onSurfaceVariant,
    );

    if (stacked) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: AppSizes.stepArrowGap,
        children: [first, arrow, second],
      );
    }
    return IntrinsicHeight(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: AppSizes.stepArrowGap,
        children: [
          Expanded(child: first),
          arrow,
          Expanded(child: second),
        ],
      ),
    );
  }
}

enum _StepState {
  done('feito'),
  available('disponível'),
  unavailable('indisponível');

  const _StepState(this.spoken);

  final String spoken;
}

/// O `step-card` do DESIGN.md.
class _StepCard extends StatelessWidget {
  const _StepCard({
    required this.number,
    required this.state,
    required this.title,
    this.help,
    this.action,
  });

  final int number;
  final _StepState state;
  final String title;
  final String? help;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Semantics(
      container: true,
      explicitChildNodes: true,
      child: Card(
        margin: EdgeInsets.zero,
        semanticContainer: false,
        child: Padding(
          padding: const EdgeInsets.all(AppSizes.stepCardPadding),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            spacing: AppSizes.stepCardGap,
            children: [
              // Número, estado, título e ajuda são lidos juntos.
              MergeSemantics(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: AppSizes.stepCardGap,
                  children: [
                    _StepNumber(number: number, state: state),
                    Text(title, style: AppTypography.titleStep),
                    if (help case final help?)
                      Text(
                        help,
                        style: theme.textTheme.bodyMedium?.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ),
                  ],
                ),
              ),
              ?action,
            ],
          ),
        ),
      ),
    );
  }
}

/// O número em círculo: cheio; só contornado no passo indisponível; "✓" no
/// feito. O estado vai por extenso ao leitor de tela.
class _StepNumber extends StatelessWidget {
  const _StepNumber({required this.number, required this.state});

  final int number;
  final _StepState state;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final unavailable = state == _StepState.unavailable;
    final foreground = unavailable ? colors.onSurfaceVariant : colors.onPrimary;
    return Semantics(
      label: 'Passo $number, ${state.spoken}',
      child: ExcludeSemantics(
        child: Container(
          width: AppSizes.stepNumber,
          height: AppSizes.stepNumber,
          alignment: Alignment.center,
          decoration: BoxDecoration(
            color: unavailable ? null : colors.primary,
            border: unavailable ? Border.all(color: colors.outline) : null,
            shape: BoxShape.circle,
          ),
          child: state == _StepState.done
              ? Icon(
                  Icons.check,
                  size: AppSizes.stepNumberIcon,
                  color: foreground,
                )
              : Text(
                  '$number',
                  style: theme.textTheme.labelLarge?.copyWith(
                    color: foreground,
                  ),
                ),
        ),
      ),
    );
  }
}

/// A grade do Início, que ainda virá, como contorno tracejado ao fundo.
class _GridOutline extends StatelessWidget {
  const _GridOutline();

  @override
  Widget build(BuildContext context) => CustomPaint(
    painter: _GridOutlinePainter(Theme.of(context).colorScheme.outlineVariant),
  );
}

class _GridOutlinePainter extends CustomPainter {
  const _GridOutlinePainter(this.color);

  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    // O espaço até os passos é pintado aqui: como padding, ele criaria rolagem.
    final area = Rect.fromLTRB(0, AppSizes.gap, size.width, size.height);
    // Numa sobra mínima, o contorno viraria um risco.
    if (area.height < AppSizes.headerHeight) return;

    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = AppSizes.outlineWidth
      ..color = color;
    final rest = size.width - AppSizes.heroColumn - AppSizes.gap;
    // Sem largura para as duas colunas, um bloco só.
    final columns = rest < AppSizes.heroColumn / 2
        ? [area]
        : [
            Rect.fromLTWH(0, area.top, AppSizes.heroColumn, area.height),
            Rect.fromLTWH(size.width - rest, area.top, rest, area.height),
          ];
    for (final column in columns) {
      final outline = Path()
        ..addRRect(
          RRect.fromRectAndRadius(
            column.deflate(AppSizes.outlineWidth / 2),
            const Radius.circular(AppRadius.md),
          ),
        );
      for (final metric in outline.computeMetrics()) {
        for (
          var start = 0.0;
          start < metric.length;
          start += AppSizes.dash + AppSizes.dashGap
        ) {
          canvas.drawPath(
            metric.extractPath(
              start,
              math.min(start + AppSizes.dash, metric.length),
            ),
            paint,
          );
        }
      }
    }
  }

  @override
  bool shouldRepaint(_GridOutlinePainter old) => old.color != color;
}
