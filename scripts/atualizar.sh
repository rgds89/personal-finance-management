#!/usr/bin/env bash
# Atualização do uso real (AD-19):
#   parar o backend -> backup -> git pull -> mvnw package + build do front -> subir o backend (aplica os changesets).
# O backup vem depois da parada: nada é gravado entre o dump e a restauração.
# Se o pull falhar, nada mudou: só religa a versão atual. Se o build ou a subida falharem, para o backend,
# restaura o backup do início e volta ao commit anterior.
# A árvore de trabalho precisa estar limpa. API_BASE_URL (variável ou .env), se definida, entra no build do front.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib/operacao.sh"

build_e_subir() {
  local api_base_url=${API_BASE_URL:-$(env_get API_BASE_URL)} extra=()
  [[ -z $api_base_url ]] || extra=(--dart-define=API_BASE_URL="$api_base_url")
  (cd "$raiz/backend" && ./mvnw -q package -DskipTests) \
    && "$raiz/scripts/build-web.sh" "${extra[@]}" \
    && subir_backend \
    && esperar_saude 180
}

voltar() {
  local backup=$1 commit_anterior=$2
  erro "a atualização falhou; voltando ao estado anterior."
  parar_backend
  restaurar_dump "$backup" || { erro "a restauração falhou. O backup está em: $backup"; return 1; }
  git -C "$raiz" reset --hard "$commit_anterior"
  info "Código em ${commit_anterior:0:7} e bancos restaurados de $backup. Subindo a versão anterior..."
  if build_e_subir; then
    info "A versão anterior voltou ao ar."
  else
    erro "a versão anterior também não subiu; veja o log em $log_dir."
  fi
  return 1
}

# Tudo dentro de uma função: o bash lê a função inteira antes de executá-la, então o `git pull`
# pode trocar este arquivo no meio do caminho sem corromper a execução.
main() {
  cd "$raiz"
  [[ -z $(git status --porcelain --untracked-files=no) ]] || { erro "há alterações não commitadas; commite ou guarde antes de atualizar."; return 1; }
  local commit_anterior backup no_ar=false
  commit_anterior=$(git rev-parse HEAD)
  exigir_mysql
  ! backend_pid >/dev/null || no_ar=true

  info "1/5 Parando o backend (nada pode gravar durante o backup)..."
  parar_backend

  info "2/5 Backup de atualização..."
  if ! "$raiz/scripts/backup.sh" atualizacao; then
    erro "o backup falhou; nada foi atualizado."
    ! $no_ar || { subir_backend && esperar_saude 180 || true; }
    return 1
  fi
  backup=$(ls -1 "$backup_dir"/atualizacao-*.sql.gz | sort | tail -n 1)

  info "3/5 Baixando a nova versão..."
  if ! git pull --ff-only; then
    # Nada mudou (código e bancos intactos): só religa a versão que já estava no ar.
    erro "o git pull falhou; nada foi atualizado."
    ! $no_ar || { subir_backend && esperar_saude 180 || true; }
    return 1
  fi

  info "4/5 Construindo backend e front, 5/5 subindo..."
  if ! build_e_subir; then
    parar_backend
    voltar "$backup" "$commit_anterior"
    return 1
  fi
  info "Atualizado: ${commit_anterior:0:7} -> $(git rev-parse --short HEAD). Backup, se precisar voltar: $backup"
}

main "$@"
exit $?
