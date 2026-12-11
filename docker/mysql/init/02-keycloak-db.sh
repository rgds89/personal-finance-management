#!/bin/bash
# Cria o banco `keycloak` (utf8mb4) e o usuário `keycloak`, com privilégios só nesse banco.
# Idempotente: pode ser executado quantas vezes for preciso.
#
# Executado automaticamente pelo entrypoint do MySQL quando o diretório de dados
# está vazio. Para aplicar em um banco já inicializado:
#   docker exec personal-finance-mysql /docker-entrypoint-initdb.d/02-keycloak-db.sh
set -euo pipefail

: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD não definido}"
: "${KEYCLOAK_DB_PASSWORD:?KEYCLOAK_DB_PASSWORD não definido}"

# A senha pode ter qualquer caractere; `\` e `'` são escapados para o literal SQL.
PASSWORD_SQL=${KEYCLOAK_DB_PASSWORD//\\/\\\\}
PASSWORD_SQL=${PASSWORD_SQL//\'/\\\'}

MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
CREATE DATABASE IF NOT EXISTS \`keycloak\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'keycloak'@'%' IDENTIFIED BY '${PASSWORD_SQL}';
ALTER USER 'keycloak'@'%' IDENTIFIED BY '${PASSWORD_SQL}';
GRANT ALL PRIVILEGES ON \`keycloak\`.* TO 'keycloak'@'%';
FLUSH PRIVILEGES;
SQL

echo "Banco 'keycloak' e usuário 'keycloak'@'%' configurados."
