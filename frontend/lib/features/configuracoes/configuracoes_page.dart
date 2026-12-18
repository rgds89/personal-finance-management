import 'package:flutter/widgets.dart';

import '../../core/routing/app_route.dart';
import '../../shared/page_header.dart';

/// Provisória: só o título, até a tela existir.
class ConfiguracoesPage extends StatelessWidget {
  const ConfiguracoesPage({super.key});

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [PageHeader(title: AppRoute.configuracoes.title)],
  );
}
