import 'dart:io';

import 'package:finance_app/core/data/resource_providers.dart';
import 'package:flutter_test/flutter_test.dart';

final _declaration = RegExp(
  r'^(?:final|const)\s+(?:[\w<>, ?]+\s+)?(\w+Provider)\b\s*=',
  multiLine: true,
);

/// O que falta registrar: de cada arquivo de [sources] que não está em
/// [exempt], os providers que [registry] não cita, ou o próprio arquivo quando
/// [registry] não o importa.
List<String> missingRegistrations(
  Map<String, String> sources,
  String registry,
  Set<String> exempt,
) => [
  for (final MapEntry(key: name, value: source) in sources.entries)
    if (!exempt.contains(name))
      if (!registry.contains("import '$name'"))
        name
      else
        for (final match in _declaration.allMatches(source))
          if (!RegExp('\\b${match[1]}\\b').hasMatch(registry))
            '$name: ${match[1]}',
];

void main() {
  test('o teste vê arquivo e provider sem registro', () {
    const sources = {
      'a_providers.dart': 'final aProvider = Provider((ref) => 1);',
      'b_providers.dart':
          'final bProvider = Provider((ref) => 1);\n'
          'final otherBProvider = Provider((ref) => 2);',
      'c_providers.dart': 'final cProvider = Provider((ref) => 1);',
    };
    const registry =
        "import 'b_providers.dart';\n"
        'final map = {Resource.balances: [bProvider]};';

    expect(missingRegistrations(sources, registry, {'c_providers.dart'}), [
      'a_providers.dart',
      'b_providers.dart: otherBProvider',
    ]);
  });

  test('todo *_providers.dart está no mapa ou é isento, com motivo', () {
    const registryName = 'resource_providers.dart';
    final sources = {
      for (final file in Directory(
        'lib/core/data',
      ).listSync(recursive: true).whereType<File>())
        if (file.path.endsWith('_providers.dart') &&
            file.uri.pathSegments.last != registryName)
          file.uri.pathSegments.last: file.readAsStringSync(),
    };
    final registry = File('lib/core/data/$registryName').readAsStringSync();

    expect(sources, contains('me_providers.dart'));
    expect(
      missingRegistrations(
        sources,
        registry,
        unregisteredProviderFiles.keys.toSet(),
      ),
      isEmpty,
    );
    // Isenção de arquivo que não existe mais fica para trás sem ninguém ver.
    expect(sources.keys, containsAll(unregisteredProviderFiles.keys));
    expect(unregisteredProviderFiles.values, everyElement(isNotEmpty));
  });
}
