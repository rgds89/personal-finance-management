import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

import 'support/lib_scanner.dart';

void main() {
  group('o scanner, em fixtures', () {
    late Directory lib;

    setUp(() {
      lib = Directory.systemTemp.createTempSync('lib_scan_');
      addTearDown(() => lib.deleteSync(recursive: true));
    });

    void write(String path, String source) {
      File('${lib.path}/$path')
        ..createSync(recursive: true)
        ..writeAsStringSync(source);
    }

    test('reporta feature que importa outra, relativo e package:', () {
      write(
        'features/inicio/relative.dart',
        "import '../importar/importar_page.dart';",
      );
      write(
        'features/inicio/widgets/absolute.dart',
        "import 'package:finance_app/features/importar/importar_page.dart';",
      );
      write(
        'features/inicio/barrel.dart',
        "export '../historico/historico_page.dart';",
      );

      expect(scanLib(lib), [
        (
          file: 'features/inicio/barrel.dart',
          uri: '../historico/historico_page.dart',
          rule: ScanRule.featureImportsFeature,
        ),
        (
          file: 'features/inicio/relative.dart',
          uri: '../importar/importar_page.dart',
          rule: ScanRule.featureImportsFeature,
        ),
        (
          file: 'features/inicio/widgets/absolute.dart',
          uri: 'package:finance_app/features/importar/importar_page.dart',
          rule: ScanRule.featureImportsFeature,
        ),
      ]);
    });

    test('reporta package:http fora de core/', () {
      write('features/inicio/api.dart', "import 'package:http/http.dart';");
      write(
        'shared/client.dart',
        "export 'package:http/browser_client.dart' show BrowserClient;",
      );

      expect(scanLib(lib), [
        (
          file: 'features/inicio/api.dart',
          uri: 'package:http/http.dart',
          rule: ScanRule.httpOutsideCore,
        ),
        (
          file: 'shared/client.dart',
          uri: 'package:http/browser_client.dart',
          rule: ScanRule.httpOutsideCore,
        ),
      ]);
    });

    test('reporta material e cupertino em import ou export, até em core/', () {
      write('core/theme.dart', "import 'package:flutter/material.dart';");
      write('shared/a.dart', 'export "package:flutter/cupertino.dart";');
      write(
        'features/inicio/page.dart',
        "import 'package:flutter/cupertino.dart' as c;",
      );
      write('main.dart', "export 'package:flutter/material.dart' show Color;");
      write(
        'shared/src_cupertino.dart',
        "import 'package:flutter/src/cupertino/colors.dart';",
      );
      write(
        'shared/src_material.dart',
        "import 'package:flutter/src/material/colors.dart';",
      );

      expect(
        [for (final v in scanLib(lib)) (v.file, v.uri, v.rule)],
        [
          (
            'core/theme.dart',
            'package:flutter/material.dart',
            ScanRule.sdkDesignLibrary,
          ),
          (
            'features/inicio/page.dart',
            'package:flutter/cupertino.dart',
            ScanRule.sdkDesignLibrary,
          ),
          (
            'main.dart',
            'package:flutter/material.dart',
            ScanRule.sdkDesignLibrary,
          ),
          (
            'shared/a.dart',
            'package:flutter/cupertino.dart',
            ScanRule.sdkDesignLibrary,
          ),
          (
            'shared/src_cupertino.dart',
            'package:flutter/src/cupertino/colors.dart',
            ScanRule.sdkDesignLibrary,
          ),
          (
            'shared/src_material.dart',
            'package:flutter/src/material/colors.dart',
            ScanRule.sdkDesignLibrary,
          ),
        ],
      );
    });

    test('vê diretiva quebrada, condicional ou depois de outra', () {
      write('shared/broken.dart', '''
import // comentário; com ponto e vírgula
    'package:flutter/material.dart'
    show Color;
''');
      write('shared/conditional.dart', '''
import 'stub.dart'
    if (dart.library.js_interop) 'package:http/browser_client.dart';
''');
      write(
        'shared/same_line.dart',
        "import 'dart:io'; import 'package:flutter/cupertino.dart';",
      );

      expect(
        [for (final v in scanLib(lib)) v.file],
        [
          'shared/broken.dart',
          'shared/conditional.dart',
          'shared/same_line.dart',
        ],
      );
    });

    test('não reporta o caso limpo', () {
      write('core/api_client.dart', "import 'package:http/http.dart';");
      write(
        'core/router.dart',
        "import '../features/inicio/inicio_page.dart';\n"
            "import '../features/importar/importar_page.dart';",
      );
      write('features/inicio/inicio_page.dart', '''
// import 'package:flutter/material.dart';
/*
import '../importar/importar_page.dart';
*/
import 'dart:async';
import 'package:flutter/widgets.dart';
import 'package:material_ui/material_ui.dart';
import 'package:finance_app/core/money/money.dart';
import 'package:finance_app/features/inicio/widgets/card.dart';
import '../../shared/badge.dart';
import 'widgets/card.dart';

const example = 'ver // import "package:flutter/material.dart";';
''');
      write(
        'features/inicio/widgets/card.dart',
        "import '../inicio_page.dart';",
      );

      expect(scanLib(lib), isEmpty);
    });
  });

  test('lib/ real não tem violação', () {
    final lib = Directory('lib');
    expect(File('lib/core/money/money.dart').existsSync(), isTrue);

    expect(scanLib(lib), isEmpty);
  });
}
