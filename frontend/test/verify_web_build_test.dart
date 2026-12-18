@TestOn('vm')
library;

import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// Um build web de mentira e uma cópia do verificador, com a sua própria lista
/// de permitidos.
final class FakeBuild {
  FakeBuild()
    : root = Directory.systemTemp.createTempSync('verificar-build-web') {
    File('../scripts/verificar-build-web.sh')
        .copySync('${root.path}/verificar-build-web.sh');
    allow('1 index.html https://conhecida.example/a\n');
    write('index.html', '<a href="https://conhecida.example/a"></a>\n');
    write(
      'flutter_bootstrap.js',
      '{"useLocalCanvasKit":true}\n'
          "    fontFallbackBaseUrl: 'assets/fonts/fallback/',\n",
    );
    for (final file in [
      'canvaskit.js',
      'canvaskit.wasm',
      'chromium/canvaskit.js',
      'chromium/canvaskit.wasm',
    ]) {
      write('canvaskit/$file', 'x');
    }
    writeManifest(families);
    for (var i = 0; i < families.length; i++) {
      write('assets/fonts/$i.ttf', 'x');
    }
  }

  /// As famílias que o build precisa trazer.
  static const families = ['Roboto', 'Noto Sans Symbols 2', 'MaterialIcons'];

  final Directory root;

  void writeManifest(List<String> names) => write(
    'assets/FontManifest.json',
    '[${[for (final (i, name) in names.indexed) '{"family":"$name","fonts":[{"asset":"fonts/$i.ttf"}]}'].join(',')}]',
  );

  File file(String path) => File('${root.path}/build/$path');

  void write(String path, String content) {
    file(path)
      ..createSync(recursive: true)
      ..writeAsStringSync(content);
  }

  void allow(String list) =>
      File('${root.path}/build-web-permitidos.txt').writeAsStringSync(list);

  ProcessResult verify() => Process.runSync('bash', [
    '${root.path}/verificar-build-web.sh',
    '${root.path}/build',
  ]);
}

void main() {
  late FakeBuild build;

  setUp(() => build = FakeBuild());
  tearDown(() => build.root.deleteSync(recursive: true));

  void expectRejected(String message) {
    final result = build.verify();
    expect(result.exitCode, 1, reason: '${result.stdout}${result.stderr}');
    expect(result.stderr, contains(message));
  }

  test('aprova o build sem nada fora do previsto', () {
    final result = build.verify();

    expect(result.exitCode, 0, reason: '${result.stderr}');
  });

  test('reprova e mostra a URL externa plantada', () {
    build.write('main.dart.js', 'fetch("https://plantada.example/x")\n');

    expectRejected('https://plantada.example/x');
  });

  for (final url in [
    'http://plantada.example',
    'ws://plantada.example',
    'wss://plantada.example',
    'fonts.gstatic.com/s/plantada',
    'fonts.googleapis.com/plantada',
  ]) {
    test('reprova $url', () {
      build.write('main.dart.js', 'fetch("$url")\n');

      expectRejected(url);
    });
  }

  test('reprova o arquivo do CanvasKit que falta', () {
    build.file('canvaskit/chromium/canvaskit.wasm').deleteSync();

    expectRejected('canvaskit/chromium/canvaskit.wasm');
  });

  for (final family in FakeBuild.families) {
    test('reprova o build sem a fonte $family', () {
      build.writeManifest([...FakeBuild.families]..remove(family));

      expectRejected('A fonte "$family"');
    });
  }

  test('reprova a URL com a barra escapada de um JSON', () {
    build.write('assets/x.json', r'{"u":"https:\/\/plantada.example"}');

    expectRejected(r'https:\/\/plantada.example');
  });

  test('reprova a ocorrência conhecida que passa da contagem', () {
    build.write(
      'index.html',
      'https://conhecida.example/a\nhttps://conhecida.example/a\n',
    );

    expectRejected('(2x, conhecidas 1x)');
  });

  test('lista de permitidos vazia não libera nada', () {
    build.allow('');

    expectRejected('https://conhecida.example/a');
  });

  test('reprova o CanvasKit que não é o local', () {
    build.write(
      'flutter_bootstrap.js',
      "    fontFallbackBaseUrl: 'assets/fonts/fallback/',\n",
    );

    expectRejected('--no-web-resources-cdn');
  });

  test('reprova fontFallbackBaseUrl só comentado', () {
    build.write(
      'flutter_bootstrap.js',
      '{"useLocalCanvasKit":true}\n'
          "    // fontFallbackBaseUrl: 'assets/fonts/fallback/',\n",
    );

    expectRejected('fontFallbackBaseUrl');
  });

  test('reprova a fonte que falta no build', () {
    build.file('assets/fonts/0.ttf').deleteSync();

    expectRejected('fonts/0.ttf');
  });
}
