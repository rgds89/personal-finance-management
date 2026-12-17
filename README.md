# personal-finance-management

## Subir o ambiente

```bash
cp .env.example .env   # preencha os segredos (vêm vazios; o compose não sobe sem eles)
docker compose up -d
```

Gere cada segredo com `openssl rand -hex 24`. O `.env` não vai para o git.

**Senha do admin do Keycloak.** `KEYCLOAK_ADMIN_PASSWORD` só vira a senha do admin no primeiro start com banco vazio. Se você a trocar no console do Keycloak, atualize o `.env` junto: o `keycloak-config-cli` autentica com esse valor e, se ele estiver defasado, sai com erro 401 e o realm versionado não é aplicado.

**Testes do backend exigem Docker.** `./mvnw test` sobe um `mysql:8.4` via Testcontainers (inclusive `@SpringBootTest` e os testes dos scripts de init). Sem daemon Docker os testes falham de propósito, em vez de serem pulados, porque cobrem a linha de base de segurança (AD-16).

O compose sobe o MySQL, o Keycloak (porta 8180, só no localhost) e, por último, o `keycloak-config-cli`, que aplica o realm de `docker/keycloak/realm-finance.json` e termina.

## Volume do MySQL já existente (atualizando de uma versão anterior)

O MySQL só executa `docker/mysql/init/*` quando o diretório de dados está **vazio** (`${HOME}/Documents/personal-finance-management/data`). Se você já tinha esse volume antes de o Keycloak entrar no compose, o banco e o usuário `keycloak` não existem e o Keycloak não consegue subir.

**Sintoma:** o MySQL fica `healthy`, mas `personal-finance-keycloak` reinicia em loop e o `keycloak-config-cli` nunca roda. `docker compose logs keycloak` mostra `Access denied for user 'keycloak'` ou `Unknown database 'keycloak'`.

**Correção** (uma vez, com o MySQL no ar; o script é idempotente e pode ser repetido):

```bash
docker exec personal-finance-mysql /docker-entrypoint-initdb.d/02-keycloak-db.sh
docker compose up -d
```

**Antes de rodar, confira as senhas.** `MYSQL_ROOT_PASSWORD` e `MYSQL_PASSWORD` no `.env` precisam ser **iguais aos valores já gravados no volume** (as versões antigas do compose usavam os defaults `root` e `finance1234`). O `.env` e os scripts de init não alteram a senha de um volume já inicializado: com o valor errado, o healthcheck do MySQL (`mysqladmin ping -uroot`) falha, o MySQL nunca fica `healthy`, o Keycloak e o `keycloak-config-cli` não sobem e o `docker exec` abaixo falha com `Access denied`. Se o volume foi criado com os defaults antigos, ponha `MYSQL_ROOT_PASSWORD=root` e `MYSQL_PASSWORD=finance1234` no `.env` (e troque as senhas depois, com `ALTER USER`, se quiser).

O primeiro comando cria o banco `keycloak` e o usuário `keycloak` (com privilégios só nesse banco) usando `KEYCLOAK_DB_PASSWORD` do `.env`. O segundo reinicia o Keycloak e roda o `keycloak-config-cli`. Se `.env` mudou, rode `docker compose up -d` antes do `docker exec`, para o container do MySQL receber as variáveis.

O mesmo vale para o usuário da aplicação (`finance`): `docker exec personal-finance-mysql /docker-entrypoint-initdb.d/01-finance-user.sh`. Esse script limita o usuário a `personal_finance` e `personal_finance_dev` e revoga o antigo `ALL PRIVILEGES ON *.*`; quem já tem o volume deve rodá-lo uma vez para que o `finance` deixe de enxergar o banco `keycloak`.

## Entrar pelo backend (história 1.2)

Com o ambiente de pé (`docker compose up -d`) e o `.env` completo, incluindo `KEYCLOAK_CLIENT_SECRET` e `APP_SECURITY_BOOTSTRAP_USERNAME` (o username do Keycloak do primeiro usuário, que o backend vincula no primeiro login; se estiver vazio ou ainda for `change-me-username`, o backend não sobe):

```bash
cd backend && ./mvnw spring-boot:run
```

Crie o usuário no console do Keycloak (`http://localhost:8180`, realm `finance`, perfil `titular`), abra `http://localhost:8383/oauth2/authorization/keycloak`, entre, e depois abra `http://localhost:8383/api/me`: devolve o seu usuário, as suas `permissions` e o `csrfToken`, que vai no header `X-XSRF-TOKEN` de todo POST, PUT, PATCH e DELETE. O front que consome isso ainda não existe; depois do login o navegador volta para `http://localhost:3000`.

**Swagger exige sessão.** Entre primeiro pela URL acima e depois abra `http://localhost:8383/swagger-ui.html` no mesmo navegador; sem sessão a resposta é 401, sem redirecionar para o login.

A sessão expira após 30 minutos sem uso e acaba quando o backend reinicia. Mudança de perfil no Keycloak só vale no próximo login. O backend só aceita conexões da própria máquina (escuta no endereço `127.0.0.1`).

Nas URLs do navegador e do front, porém, use sempre `localhost`, nunca `127.0.0.1`: a origem do CORS e o redirect do Keycloak são exatos.

## Quem entra e como sair (história 1.5)

Só entra quem tem cadastro no app. O primeiro login liga o usuário do Keycloak ao app de três formas, nesta ordem: já ligado (pelo `iss` e `sub`); o `APP_SECURITY_BOOTSTRAP_USERNAME`, só com a tabela `app_user` vazia; ou um `app_user` ativo pré-cadastrado com o mesmo username (em minúsculas) e sem login ligado ao mesmo issuer. Toda falha volta para `http://localhost:3000` sem sessão, com `?login-erro=` e um motivo:

| Motivo | Quando |
| --- | --- |
| `usuario-nao-cadastrado` | o username não tem `app_user` |
| `usuario-inativo` | o `app_user` está inativo |
| `falha-login` | qualquer outra falha: `iss` diferente, token inválido, erro do Keycloak, username já ligado a outra conta |

Se o realm do Keycloak for recriado (o `sub` muda, o issuer fica igual), o login do usuário existente é recusado com `falha-login`. Para entrar de novo, apague só a linha de `user_login` desse usuário e entre outra vez; o `app_user` fica, porque `created_by_user_id` e `updated_by_user_id` apontam para ele. Se o `public-url` mudar (o issuer muda), o usuário ainda não tem login nesse issuer e o primeiro login cria um novo `user_login` sozinho, sem recusa.

Toda gravação de domínio registra o autor (`created_by_user_id`, `updated_by_user_id`) com o id do usuário da sessão. Job e tarefas de subida, sem usuário, gravam nulo na inserção; numa atualização o `updated_by_user_id` não muda.

`POST /api/logout`, com o header `X-XSRF-TOKEN`, encerra a sessão no Keycloak (com o `refresh_token` da sessão), invalida a sessão do app, apaga o cookie e responde 204, sem redirecionar. Se o Keycloak estiver fora do ar, o logout local acontece mesmo assim e o backend registra um aviso.
