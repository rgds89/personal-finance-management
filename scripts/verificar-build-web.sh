#!/usr/bin/env bash
# Confere que o build web não busca nada fora do computador (AD-14):
#   1. toda ocorrência de http://, https://, ws://, wss://, gstatic ou
#      googleapis em build/web precisa estar em build-web-permitidos.txt, por
#      arquivo e sem passar da contagem;
#   2. o CanvasKit e as fontes precisam sair do próprio build.
#
# Uso: verificar-build-web.sh [--listar] [pasta do build]
#   --listar  imprime as ocorrências no formato da lista, para revisá-la depois
#             de trocar a versão do Flutter ou de um pacote.
set -euo pipefail
export LC_ALL=C

scripts_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
allowed=$scripts_dir/build-web-permitidos.txt

list=false
if [[ ${1:-} == --listar ]]; then
  list=true
  shift
fi
build=${1:-$scripts_dir/../frontend/build/web}

if [[ ! -f $build/index.html ]]; then
  echo "Não há build web em $build (rode: flutter build web --no-web-resources-cdn)." >&2
  exit 2
fi

# `\\?/`: em JSON a barra pode vir escapada (https:\/\/).
pattern='((https?|wss?):(\\?/){2}|[A-Za-z0-9._/-]*(gstatic|googleapis))[A-Za-z0-9._~:/?#@!$&*+,;=%-]*'

# "contagem arquivo ocorrência", uma por linha. grep sai com 1 quando não acha.
found=$(cd "$build" && grep -raoiE "$pattern" .) || [[ $? -eq 1 ]]
current=$(printf '%s\n' "$found" | sed -n 's|^\./\([^:]*\):|\1 |p' | sort | uniq -c | awk '{print $1, $2, $3}')

if $list; then
  printf '%s\n' "$current"
  exit 0
fi

status=0

unknown=$(printf '%s\n' "$current" | awk '
  FILENAME == ARGV[1] { if (NF == 3 && $1 !~ /^#/) max[$2 " " $3] = $1; next }
  NF == 3 && $1 + 0 > max[$2 " " $3] + 0 { print "  " $2 ": " $3 " (" $1 "x, conhecidas " max[$2 " " $3] + 0 "x)" }
' "$allowed" -)
if [[ -n $unknown ]]; then
  echo "Ocorrências fora de $(basename "$allowed"):" >&2
  printf '%s\n' "$unknown" >&2
  status=1
fi

fail() {
  echo "$1" >&2
  status=1
}

bootstrap=$build/flutter_bootstrap.js
grep -q '"useLocalCanvasKit":true' "$bootstrap" 2>/dev/null ||
  fail "O CanvasKit não é o local: faltou --no-web-resources-cdn."
for file in canvaskit.js canvaskit.wasm chromium/canvaskit.js chromium/canvaskit.wasm; do
  [[ -s $build/canvaskit/$file ]] || fail "Falta canvaskit/$file no build."
done
grep -qE "^[[:space:]]*fontFallbackBaseUrl: *'assets/" "$bootstrap" 2>/dev/null ||
  fail "flutter_bootstrap.js não aponta fontFallbackBaseUrl para dentro de assets/."

manifest=$build/assets/FontManifest.json
# Sem "Roboto", o engine a baixa antes de desenhar o primeiro quadro.
for family in Roboto 'Noto Sans Symbols 2' MaterialIcons; do
  grep -q "\"family\":\"$family\"" "$manifest" 2>/dev/null ||
    fail "A fonte \"$family\" não está no build."
done
while read -r asset; do
  if [[ $asset == *:* || $asset == //* || ! -s $build/assets/$asset ]]; then
    fail "Fonte do FontManifest.json que não está no build: $asset"
  fi
done < <(grep -oE '"asset":"[^"]*"' "$manifest" 2>/dev/null | cut -d'"' -f4)

if [[ $status -eq 0 ]]; then
  echo "Build web verificado: nada fora do previsto, CanvasKit e fontes locais."
fi
exit $status
