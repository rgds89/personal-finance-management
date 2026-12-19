@TestOn('vm')
library;

import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// Uma cópia do `build-web.sh` num projeto de mentira: o `flutter` anota os
/// argumentos que recebeu, e o verificador só anota que rodou.
final class FakeProject {
  FakeProject() : root = Directory.systemTemp.createTempSync('build-web') {
    Directory('${root.path}/frontend').createSync();
    Directory('${root.path}/scripts').createSync();
    File('../scripts/build-web.sh')
        .copySync('${root.path}/scripts/build-web.sh');
    _executable(
      'bin/flutter',
      'printf "%s\\n" "\$@" > "${root.path}/flutter-args"\n'
          'exit "\${FLUTTER_EXIT:-0}"\n',
    );
    _executable(
      'scripts/verificar-build-web.sh',
      'touch "${root.path}/verificado"\n',
    );
  }

  final Directory root;

  void _executable(String path, String body) {
    final file = File('${root.path}/$path')
      ..createSync(recursive: true)
      ..writeAsStringSync('#!/usr/bin/env bash\n$body');
    Process.runSync('chmod', ['+x', file.path]);
  }

  void env(String content) =>
      File('${root.path}/.env').writeAsStringSync(content);

  ProcessResult build({List<String> options = const [], int flutterExit = 0}) =>
      Process.runSync(
        'bash',
        ['${root.path}/scripts/build-web.sh', ...options],
        environment: {
          'PATH': '${root.path}/bin:${Platform.environment['PATH']}',
          'FLUTTER_EXIT': '$flutterExit',
        },
      );

  List<String> get flutterArgs =>
      File('${root.path}/flutter-args').readAsLinesSync();

  bool get verified => File('${root.path}/verificado').existsSync();
}

void main() {
  late FakeProject project;

  setUp(() => project = FakeProject());
  tearDown(() => project.root.deleteSync(recursive: true));

  /// O build com [owner], e mais nada vindo do `.env`.
  List<String> expected(String owner) => [
    'build',
    'web',
    '--no-web-resources-cdn',
    '--dart-define=OWNER_DISPLAY_NAME=$owner',
  ];

  void expectOwner(String owner) {
    final result = project.build();
    expect(result.exitCode, 0, reason: '${result.stdout}${result.stderr}');
    expect(project.flutterArgs, expected(owner));
    expect(project.verified, isTrue);
  }

  test('sem .env: nome vazio', () => expectOwner(''));

  for (final (name, env, owner) in [
    ('sem a variável', 'MYSQL_PASSWORD=segredo\n', ''),
    ('sem aspas', 'OWNER_DISPLAY_NAME=Ana Maria\n', 'Ana Maria'),
    ('aspas duplas', 'OWNER_DISPLAY_NAME="Ana Maria"\n', 'Ana Maria'),
    ('aspas simples', "OWNER_DISPLAY_NAME='Ana Maria'\n", 'Ana Maria'),
    ('fim de linha do Windows', 'OWNER_DISPLAY_NAME=Ana\r\n', 'Ana'),
    (
      'linha repetida: vale a última',
      'OWNER_DISPLAY_NAME=Antiga\nOWNER_DISPLAY_NAME=Ana\n',
      'Ana',
    ),
  ]) {
    test(name, () {
      project.env(env);
      expectOwner(owner);
    });
  }

  test('só o nome sai do .env: nenhum segredo chega ao compilador', () {
    project.env(
      'MYSQL_PASSWORD=segredo-mysql\n'
      'OWNER_DISPLAY_NAME=Ana\n'
      'KEYCLOAK_CLIENT_SECRET=segredo-keycloak\n',
    );

    expectOwner('Ana');
  });

  test('as opções extras vão para o flutter build', () {
    const option = '--dart-define=API_BASE_URL=http://exemplo';

    expect(project.build(options: [option]).exitCode, 0);

    expect(project.flutterArgs, [...expected(''), option]);
  });

  test('build que falha não é verificado', () {
    expect(project.build(flutterExit: 1).exitCode, isNot(0));

    expect(project.verified, isFalse);
  });
}
