#!/usr/bin/env bash
# Funções compartilhadas pelos scripts de operação (AD-19). Não se executa: `source`.
# Quem carrega precisa ter `set -euo pipefail`.

raiz=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
backup_dir=${PF_BACKUP_DIR:-$HOME/personal-finance-backup}
state_dir=${PF_STATE_DIR:-$HOME/.local/state/personal-finance}
log_dir=$state_dir/logs
pid_file=$state_dir/backend.pid
mysql_container=${PF_MYSQL_CONTAINER:-personal-finance-mysql}
keycloak_container=${PF_KEYCLOAK_CONTAINER:-personal-finance-keycloak}
real_database=personal_finance
health_url=http://127.0.0.1:8383/actuator/health

info() { printf '%s\n' "$*"; }
aviso() { printf 'Aviso: %s\n' "$*" >&2; }
erro() { printf 'Erro: %s\n' "$*" >&2; }

# Valor de uma variável do .env, sem executá-lo. Aceita aspas em volta.
env_get() {
  local valor=
  if [[ -f $raiz/.env ]]; then
    valor=$(sed -n "s/^$1=//p" "$raiz/.env" | tail -n 1)
    valor=${valor%$'\r'}
    if [[ $valor == \"*\" || $valor == \'*\' ]]; then
      valor=${valor:1:-1}
    fi
    # `~` não é expandido por quem lê o .env (compose, Spring): aqui valeria como texto.
    if [[ $valor == "~" || $valor == "~/"* ]]; then
      valor=$HOME${valor:1}
    fi
  fi
  printf '%s' "$valor"
}

mysql_no_ar() {
  docker exec "$mysql_container" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqladmin ping -h 127.0.0.1 -uroot --silent' >/dev/null 2>&1
}

exigir_mysql() {
  mysql_no_ar || { erro "o MySQL ($mysql_container) não está no ar. Rode 'docker compose up -d' na raiz do projeto."; exit 1; }
}

# Dump consistente dos dois bancos, no mesmo instante (--single-transaction), comprimido em $1.
# A senha do root vem do ambiente do container, nunca da linha de comando do host.
# --add-drop-database: restaurar apaga o banco antes, sem sobras de tabelas criadas depois do backup.
dump_bancos() {
  local destino=$1 parcial=$1.parcial
  rm -f "$parcial"
  if ! docker exec "$mysql_container" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot \
      --single-transaction --routines --triggers --events --add-drop-database --default-character-set=utf8mb4 \
      --databases personal_finance keycloak' | gzip -c >"$parcial"; then
    rm -f "$parcial"
    return 1
  fi
  gzip -t "$parcial" && [[ -s $parcial ]] || { rm -f "$parcial"; return 1; }
  mv "$parcial" "$destino"
}

# Restaura o dump $1 (gerado por dump_bancos) por cima dos dois bancos. O Keycloak para durante a restauração,
# porque ele mantém conexões e sessões no banco `keycloak`.
restaurar_dump() {
  local dump=$1
  [[ -s $dump ]] || { erro "dump não encontrado: $dump"; return 1; }
  gzip -t "$dump" 2>/dev/null || { erro "dump corrompido, nada foi restaurado: $dump"; return 1; }
  docker stop "$keycloak_container" >/dev/null 2>&1 || true
  local status=0
  gzip -dc "$dump" | docker exec -i "$mysql_container" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --default-character-set=utf8mb4' || status=$?
  docker start "$keycloak_container" >/dev/null 2>&1 || aviso "não consegui religar o Keycloak: rode 'docker compose up -d'."
  return $status
}

# Pid do backend do uso real, ou falha. O pid fica em disco e sobrevive ao reboot, quando outro processo pode herdá-lo:
# só vale se o processo for o `java -jar` do backend/target deste projeto.
backend_pid() {
  [[ -f $pid_file ]] || return 1
  local pid comando
  pid=$(<"$pid_file")
  [[ $pid =~ ^[0-9]+$ ]] && kill -0 "$pid" 2>/dev/null || return 1
  comando=$(ps -p "$pid" -o args= 2>/dev/null || true)
  [[ $comando == *" -jar $raiz/backend/target/"* ]] || return 1
  printf '%s' "$pid"
}

parar_backend() {
  local pid
  if pid=$(backend_pid); then
    info "Parando o backend (pid $pid)..."
    kill "$pid"
    local i
    for i in $(seq 1 30); do
      kill -0 "$pid" 2>/dev/null || break
      sleep 1
    done
    if kill -0 "$pid" 2>/dev/null; then
      aviso "o backend não parou em 30 s; forçando."
      kill -9 "$pid" 2>/dev/null || true
    fi
  fi
  rm -f "$pid_file"
}

jar_do_backend() {
  local jar
  jar=$(ls -t "$raiz"/backend/target/*.jar 2>/dev/null | grep -v '\.original$' | head -n 1 || true)
  [[ -n $jar ]] || { erro "não há jar em backend/target. Rode scripts/atualizar.sh (ou 'cd backend && ./mvnw package')."; return 1; }
  printf '%s' "$jar"
}

# Sobe o jar do uso real (sem devtools) em segundo plano, com o log do dia.
subir_backend() {
  local jar log
  jar=$(jar_do_backend)
  mkdir -p "$log_dir"
  find "$log_dir" -name 'backend-*.log' -mtime +30 -delete
  log=$log_dir/backend-$(date +%F).log
  # Na raiz do projeto, para o Spring achar o .env.
  (
    cd "$raiz"
    MYSQL_DATABASE=$real_database setsid nohup java -Duser.timezone=America/Sao_Paulo -jar "$jar" >>"$log" 2>&1 &
    echo $! >"$pid_file"
  )
  info "Backend subindo (pid $(<"$pid_file")). Log: $log"
}

# Espera o backend ficar saudável. Falha se o processo morrer ou o prazo ($1, em segundos) estourar.
esperar_saude() {
  local prazo=${1:-180} i
  for ((i = 0; i < prazo; i++)); do
    backend_pid >/dev/null || { erro "o backend parou antes de ficar saudável."; return 1; }
    if curl -fsS -m 2 "$health_url" 2>/dev/null | grep -q '"status" *: *"UP"'; then
      return 0
    fi
    sleep 1
  done
  erro "o backend não ficou saudável em ${prazo}s."
  return 1
}
