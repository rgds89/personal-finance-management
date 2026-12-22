#!/bin/bash
# Garante que o usuário da aplicação (MYSQL_USER) exista com a senha do .env
# e tenha privilégios só nos bancos da aplicação: MYSQL_DATABASE (personal_finance)
# e personal_finance_dev. Sem privilégios globais e sem GRANT OPTION: o usuário da
# aplicação não enxerga o schema `keycloak` (hashes de senha, sessões, client secrets).
#
# Cria o banco de desenvolvimento (personal_finance_dev, AD-19) se ainda não existir.
#
# Idempotente: revoga qualquer concessão anterior (inclusive o antigo ALL PRIVILEGES ON *.*
# com GRANT OPTION e PROXY) antes de conceder de novo.
#
# Executado automaticamente pelo entrypoint do MySQL quando o diretório de dados
# está vazio. Para aplicar em um banco já inicializado:
#   docker exec personal-finance-mysql /docker-entrypoint-initdb.d/01-finance-user.sh
set -euo pipefail

: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD não definido}"
: "${MYSQL_USER:?MYSQL_USER não definido}"
: "${MYSQL_PASSWORD:?MYSQL_PASSWORD não definido}"
: "${MYSQL_DATABASE:?MYSQL_DATABASE não definido}"

# Usuário e banco entram em SQL como identificador/literal: só [A-Za-z0-9_].
# A senha pode ter qualquer caractere; `\` e `'` são escapados para o literal SQL.
[[ "$MYSQL_USER" =~ ^[A-Za-z0-9_]+$ ]] || { echo "MYSQL_USER só pode ter letras, números e _" >&2; exit 1; }
[[ "$MYSQL_DATABASE" =~ ^[A-Za-z0-9_]+$ ]] || { echo "MYSQL_DATABASE só pode ter letras, números e _" >&2; exit 1; }
PASSWORD_SQL=${MYSQL_PASSWORD//\\/\\\\}
PASSWORD_SQL=${PASSWORD_SQL//\'/\\\'}

MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
CREATE DATABASE IF NOT EXISTS \`personal_finance_dev\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '${MYSQL_USER}'@'%' IDENTIFIED BY '${PASSWORD_SQL}';
ALTER USER '${MYSQL_USER}'@'%' IDENTIFIED BY '${PASSWORD_SQL}';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM '${MYSQL_USER}'@'%';
GRANT ALL PRIVILEGES ON \`${MYSQL_DATABASE}\`.* TO '${MYSQL_USER}'@'%';
GRANT ALL PRIVILEGES ON \`personal_finance_dev\`.* TO '${MYSQL_USER}'@'%';
FLUSH PRIVILEGES;
SQL

echo "Usuário '${MYSQL_USER}'@'%' configurado só em '${MYSQL_DATABASE}' e 'personal_finance_dev'."
