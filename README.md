# personal-finance-management

## Subir o ambiente

```bash
cp .env.example .env   # ajuste as senhas
docker compose up -d
```

O compose sobe o MySQL, o Keycloak (porta 8180, só no localhost) e, por último, o `keycloak-config-cli`, que aplica o realm de `docker/keycloak/realm-finance.json` e termina.

## Volume do MySQL já existente (atualizando de uma versão anterior)

O MySQL só executa `docker/mysql/init/*` quando o diretório de dados está **vazio** (`${HOME}/Documents/personal-finance-management/data`). Se você já tinha esse volume antes de o Keycloak entrar no compose, o banco e o usuário `keycloak` não existem e o Keycloak não consegue subir.

**Sintoma:** o MySQL fica `healthy`, mas `personal-finance-keycloak` reinicia em loop e o `keycloak-config-cli` nunca roda. `docker compose logs keycloak` mostra `Access denied for user 'keycloak'` ou `Unknown database 'keycloak'`.

**Correção** (uma vez, com o MySQL no ar; o script é idempotente e pode ser repetido):

```bash
docker exec personal-finance-mysql /docker-entrypoint-initdb.d/02-keycloak-db.sh
docker compose up -d
```

O primeiro comando cria o banco `keycloak` e o usuário `keycloak` (com privilégios só nesse banco) usando `KEYCLOAK_DB_PASSWORD` do `.env`. O segundo reinicia o Keycloak e roda o `keycloak-config-cli`. Se `.env` mudou, rode `docker compose up -d` antes do `docker exec`, para o container do MySQL receber as variáveis.

O mesmo vale para o usuário da aplicação (`finance`): `docker exec personal-finance-mysql /docker-entrypoint-initdb.d/01-finance-user.sh`. Esse script limita o usuário a `personal_finance` e `personal_finance_dev` e revoga o antigo `ALL PRIVILEGES ON *.*`; quem já tem o volume deve rodá-lo uma vez para que o `finance` deixe de enxergar o banco `keycloak`.
