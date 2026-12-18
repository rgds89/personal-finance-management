/// Varredura das fronteiras de `lib/` (AD-11).
library;

import 'dart:io';

enum ScanRule {
  /// Uma feature importa outra.
  featureImportsFeature,

  /// `package:http` fora de `core/`.
  httpOutsideCore,

  /// `material.dart` ou `cupertino.dart` do SDK, em qualquer lugar.
  sdkDesignLibrary,
}

/// [file] é relativo a `lib/`; [uri] é o texto do import ou export.
typedef Violation = ({String file, String uri, ScanRule rule});

// Strings entram na alternância para que um `//` dentro delas não vire
// comentário.
final _stringOrComment = RegExp(
  r"""('''[\s\S]*?'''|"""
  r'''"""[\s\S]*?"""|'(?:\\.|[^'\\\n])*'|'''
  r'''"(?:\\.|[^"\\\n])*")|//[^\n]*|/\*[\s\S]*?\*/''',
);

// Só o começo de linha ou o que segue um `;`. O corpo vai até o `;`, o que
// cobre diretivas quebradas em várias linhas e imports condicionais.
final _directive = RegExp(
  r'''(?<=^|;)[ \t]*(?:import|export)\s*(r?['"][^;]*);''',
  multiLine: true,
);

final _literal = RegExp(r'''(['"])(.*?)\1''');

final _sdkDesignLibrary = RegExp(
  r'^package:flutter/(src/)?(material|cupertino)(\.dart$|/)',
);

List<Violation> scanLib(Directory lib, {String packageName = 'finance_app'}) {
  final root = lib.absolute.uri.path;
  final files =
      lib.absolute
          .listSync(recursive: true)
          .whereType<File>()
          .where((file) => file.path.endsWith('.dart'))
          .toList()
        ..sort((a, b) => a.path.compareTo(b.path));

  return [
    for (final file in files)
      ..._scanFile(
        file.uri.path.substring(root.length),
        file.readAsStringSync(),
        packageName,
      ),
  ];
}

Iterable<Violation> _scanFile(
  String path,
  String source,
  String packageName,
) sync* {
  final code = source.replaceAllMapped(
    _stringOrComment,
    (match) => match[1] ?? ' ',
  );
  final feature = _featureOf(path);

  for (final directive in _directive.allMatches(code)) {
    for (final literal in _literal.allMatches(directive[1]!)) {
      final uri = literal[2]!;
      Violation violation(ScanRule rule) => (file: path, uri: uri, rule: rule);

      if (_sdkDesignLibrary.hasMatch(uri)) {
        yield violation(ScanRule.sdkDesignLibrary);
      }
      if (uri.startsWith('package:http/') && !path.startsWith('core/')) {
        yield violation(ScanRule.httpOutsideCore);
      }
      if (feature != null) {
        final target = _pathInLib(path, uri, packageName);
        final targetFeature = target == null ? null : _featureOf(target);
        if (targetFeature != null && targetFeature != feature) {
          yield violation(ScanRule.featureImportsFeature);
        }
      }
    }
  }
}

String? _featureOf(String path) {
  final segments = path.split('/');
  return segments.length > 1 && segments.first == 'features'
      ? segments[1]
      : null;
}

/// Caminho, relativo a `lib/`, do arquivo que [uri] aponta a partir de [from];
/// `null` se for de outro pacote, do SDK ou de fora de `lib/`.
String? _pathInLib(String from, String uri, String packageName) {
  const root = '/lib/';
  final base = Uri.parse('file://$root$from');
  final own = 'package:$packageName/';
  final Uri target;
  if (uri.startsWith(own)) {
    target = base.resolve('$root${uri.substring(own.length)}');
  } else if (Uri.tryParse(uri) case final parsed? when !parsed.hasScheme) {
    target = base.resolveUri(parsed);
  } else {
    return null;
  }
  return target.path.startsWith(root)
      ? target.path.substring(root.length)
      : null;
}
