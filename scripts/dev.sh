#!/usr/bin/env bash
# Desenvolvimento (AD-19): `./mvnw spring-boot:run` no banco personal_finance_dev, com o devtools.
# O mesmo MySQL e o mesmo Keycloak do uso real; importações de teste só aqui.
# O banco do uso real tem de estar com o backend parado (a porta 8383 é a mesma).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib/operacao.sh"

if pid=$(backend_pid); then
  erro "o backend do uso real está rodando (pid $pid) e usa a porta 8383. Pare-o antes."
  exit 1
fi

# O `finance` não tem privilégio global: sem o banco de desenvolvimento o JDBC responde "Access denied", sem dizer o motivo.
exigir_mysql
docker exec "$mysql_container" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -e "SHOW DATABASES LIKE '"'"'personal_finance_dev'"'"'"' \
  | grep -qx personal_finance_dev \
  || { erro "o banco personal_finance_dev não existe. Rode: docker exec $mysql_container /docker-entrypoint-initdb.d/01-finance-user.sh"; exit 1; }

cd "$raiz/backend"
# A variável do processo vale mais que o .env: o dev nunca grava em personal_finance.
export MYSQL_DATABASE=personal_finance_dev
exec ./mvnw spring-boot:run "$@"
