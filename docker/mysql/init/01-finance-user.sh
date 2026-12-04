#!/bin/bash
# Garante que o usuário da aplicação (MYSQL_USER) exista com a senha do .env
# e tenha os mesmos privilégios do root (globais + GRANT OPTION + PROXY).
#
# Executado automaticamente pelo entrypoint do MySQL quando o diretório de dados
# está vazio. Para aplicar em um banco já inicializado:
#   docker exec personal-finance-mysql /docker-entrypoint-initdb.d/01-finance-user.sh
set -euo pipefail

: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD não definido}"
: "${MYSQL_USER:?MYSQL_USER não definido}"
: "${MYSQL_PASSWORD:?MYSQL_PASSWORD não definido}"

MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
CREATE USER IF NOT EXISTS '${MYSQL_USER}'@'%' IDENTIFIED BY '${MYSQL_PASSWORD}';
ALTER USER '${MYSQL_USER}'@'%' IDENTIFIED BY '${MYSQL_PASSWORD}';
GRANT ALL PRIVILEGES ON *.* TO '${MYSQL_USER}'@'%' WITH GRANT OPTION;
GRANT PROXY ON ''@'' TO '${MYSQL_USER}'@'%' WITH GRANT OPTION;
FLUSH PRIVILEGES;
SQL

echo "Usuário '${MYSQL_USER}'@'%' configurado com privilégios equivalentes ao root."
