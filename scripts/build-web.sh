#!/usr/bin/env bash
# Build web do app: leva o OWNER_DISPLAY_NAME do .env para o front (AD-12) e
# confere que o resultado não busca nada fora do computador (AD-14).
#
# Uso: build-web.sh [opções extras do flutter build web]
# Só essa variável sai do .env: os segredos não passam pelo compilador.
set -euo pipefail

root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)

owner=
if [[ -f $root/.env ]]; then
  owner=$(sed -n 's/^OWNER_DISPLAY_NAME=//p' "$root/.env" | tail -n 1)
  owner=${owner%$'\r'}
  # Aspas em volta do valor, como o compose e o Spring aceitam.
  if [[ $owner == \"*\" || $owner == \'*\' ]]; then
    owner=${owner:1:-1}
  fi
fi

cd "$root/frontend"
flutter build web --no-web-resources-cdn --dart-define=OWNER_DISPLAY_NAME="$owner" "$@"
"$root/scripts/verificar-build-web.sh"
