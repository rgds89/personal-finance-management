#!/usr/bin/env bash
# Restauração testada (AD-19), no fechamento de cada mês: restaura o dump mais recente de
# ~/personal-finance-backup num MySQL descartável (mysql:8.4, sem porta publicada, apagado no fim)
# e roda o Liquibase `validate` e `status` sobre o resultado. Não toca no banco do uso real.
#
# Uso: testar-restauracao.sh [arquivo.sql.gz]   (sem argumento, usa o dump mais recente)
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib/operacao.sh"

liquibase_image=liquibase/liquibase:5.0.5
mysql_image=mysql:8.4

dump=${1:-}
if [[ -z $dump ]]; then
  dump=$(ls -t "$backup_dir"/*.sql.gz 2>/dev/null | head -n 1 || true)
fi
[[ -n $dump && -s $dump ]] || { erro "nenhum backup encontrado em $backup_dir. Rode scripts/backup.sh primeiro."; exit 1; }
gzip -t "$dump" || { erro "o arquivo está corrompido: $dump"; exit 1; }

nome=pf-restauracao-$$
rede=$nome
senha=$(openssl rand -hex 16)

limpar() {
  # -v: a imagem do MySQL declara VOLUME, e o volume anônimo guardaria os bancos restaurados.
  docker rm -fv "$nome" >/dev/null 2>&1 || true
  docker network rm "$rede" >/dev/null 2>&1 || true
}
trap limpar EXIT

info "Backup: $dump"
info "Subindo um MySQL descartável ($nome)..."
docker network create "$rede" >/dev/null
docker run -d --name "$nome" --network "$rede" -e MYSQL_ROOT_PASSWORD="$senha" "$mysql_image" >/dev/null

# O entrypoint sobe um servidor temporário (sem rede) e reinicia: só a resposta por TCP vale.
pronto=false
for _ in $(seq 1 90); do
  if docker exec -e MYSQL_PWD="$senha" "$nome" mysql -h127.0.0.1 -uroot -e 'SELECT 1' >/dev/null 2>&1; then
    pronto=true
    break
  fi
  sleep 2
done
$pronto || { erro "o MySQL descartável não ficou pronto."; exit 1; }

info "Restaurando..."
gzip -dc "$dump" | docker exec -i -e MYSQL_PWD="$senha" "$nome" mysql -h127.0.0.1 -uroot --default-character-set=utf8mb4
for banco in "$real_database" keycloak; do
  tabelas=$(docker exec -e MYSQL_PWD="$senha" "$nome" mysql -h127.0.0.1 -uroot -N -e \
    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$banco'")
  [[ $tabelas -gt 0 ]] || { erro "o banco '$banco' voltou sem tabelas."; exit 1; }
  info "  $banco: $tabelas tabelas"
done

info "Liquibase validate e status..."
liquibase=(docker run --rm --network "$rede" -v "$raiz/backend/src/main/resources:/liquibase/changelog:ro"
  -e LIQUIBASE_COMMAND_URL="jdbc:mysql://$nome:3306/$real_database" -e LIQUIBASE_COMMAND_USERNAME=root
  -e LIQUIBASE_COMMAND_PASSWORD="$senha" -e LIQUIBASE_COMMAND_CHANGELOG_FILE=db/changelog/db.changelog-master.yaml
  -e LIQUIBASE_SEARCH_PATH=/liquibase/changelog -e INSTALL_MYSQL=true "$liquibase_image")
"${liquibase[@]}" validate
"${liquibase[@]}" status

info "Restauração testada: $(basename "$dump") restaurou os dois bancos (com tabelas) e o Liquibase validate passou."
