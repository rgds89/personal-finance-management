/// O que só o navegador sabe fazer. Na VM dos testes vale o stub.
library;

export 'platform_file.dart';
export 'platform_stub.dart' if (dart.library.js_interop) 'platform_web.dart';
