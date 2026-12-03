import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:http/http.dart' as http;

void main() => runApp(const ControleFinanceiro());

class ControleFinanceiro extends StatelessWidget {
  const ControleFinanceiro({super.key});

  @override
  Widget build(BuildContext context) {
    const portugues = Locale('pt', 'BR');
    return MaterialApp(
      title: 'Controle financeiro pessoal',
      debugShowCheckedModeBanner: false,
      locale: portugues,
      supportedLocales: const [portugues],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF00695C)),
      ),
      routes: {
        '/': (context) => const Inicio(),
        '/fontes': (context) => const TelaFontes(),
      },
    );
  }
}

class Inicio extends StatelessWidget {
  const Inicio({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Controle financeiro pessoal')),
      body: Center(
        child: FilledButton.icon(
          onPressed: () => Navigator.pushNamed(context, '/fontes'),
          icon: const Icon(Icons.account_balance_outlined),
          label: const Text('Fontes'),
        ),
      ),
    );
  }
}

class TelaFontes extends StatefulWidget {
  const TelaFontes({super.key});

  @override
  State<TelaFontes> createState() => _TelaFontesState();
}

class _TelaFontesState extends State<TelaFontes> {
  late Future<List<Fonte>> _consulta;

  @override
  void initState() {
    super.initState();
    _consulta = consultarFontes();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Fontes')),
      body: FutureBuilder<List<Fonte>>(
        future: _consulta,
        builder: (context, resultado) {
          if (resultado.connectionState != ConnectionState.done) {
            return const Center(
              child: CircularProgressIndicator(
                semanticsLabel: 'Carregando fontes',
              ),
            );
          }

          if (resultado.hasError) {
            return Center(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Text('Não foi possível carregar as fontes.'),
                    const SizedBox(height: 16),
                    FilledButton(
                      onPressed: () {
                        setState(() => _consulta = consultarFontes());
                      },
                      child: const Text('Tentar novamente'),
                    ),
                  ],
                ),
              ),
            );
          }

          final fontes = resultado.requireData;
          if (fontes.isEmpty) {
            return const Center(child: Text('Nenhuma fonte cadastrada.'));
          }

          return Align(
            alignment: Alignment.topCenter,
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 720),
              child: ListView.separated(
                padding: const EdgeInsets.all(24),
                itemCount: fontes.length,
                separatorBuilder: (context, index) => const Divider(),
                itemBuilder: (context, index) {
                  final fonte = fontes[index];
                  final atualizacao = fonte.ultimaAtualizacao;
                  final localizacao = MaterialLocalizations.of(context);
                  final data = atualizacao == null
                      ? 'Sem atualização registrada'
                      : 'Última atualização: '
                            '${localizacao.formatShortDate(atualizacao)} às '
                            '${localizacao.formatTimeOfDay(TimeOfDay.fromDateTime(atualizacao))}';
                  return ListTile(
                    title: Text(fonte.apelido),
                    subtitle: Text(
                      '${fonte.instituicao} · ${fonte.tipo}\n$data',
                    ),
                  );
                },
              ),
            ),
          );
        },
      ),
    );
  }
}

Future<List<Fonte>> consultarFontes() async {
  final resposta = await http
      .get(
        Uri.base.resolve('/api/v1/fontes'),
        headers: {'Accept': 'application/json'},
      )
      .timeout(const Duration(seconds: 10));
  if (resposta.statusCode != 200) {
    throw const FormatException('Consulta de fontes indisponível.');
  }

  final fontes = jsonDecode(utf8.decode(resposta.bodyBytes)) as List<dynamic>;
  return fontes
      .map((item) => Fonte.fromJson(item as Map<String, dynamic>))
      .toList();
}

class Fonte {
  const Fonte(
    this.apelido,
    this.instituicao,
    this.tipo,
    this.ultimaAtualizacao,
  );

  factory Fonte.fromJson(Map<String, dynamic> json) {
    final atualizacao = json['ultimaAtualizacaoEm'] as String?;
    final tipo = json['tipo'] as String;
    return Fonte(
      json['apelido'] as String,
      json['instituicao'] as String,
      switch (tipo.toUpperCase()) {
        'CONTA' => 'Conta',
        'CARTAO' => 'Cartão',
        _ => tipo,
      },
      atualizacao == null ? null : DateTime.parse(atualizacao).toLocal(),
    );
  }

  final String apelido;
  final String instituicao;
  final String tipo;
  final DateTime? ultimaAtualizacao;
}
