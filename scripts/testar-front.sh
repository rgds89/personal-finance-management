#!/usr/bin/env bash
# Verifica o front: análise, testes na VM e os testes que só rodam no Chrome
# (o que o `flutter test` sozinho pula).
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/../frontend"
flutter analyze
flutter test
flutter test --platform chrome test/platform_web_test.dart
