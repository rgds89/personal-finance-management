# personal-finance-management

## Subir o ambiente

```bash
cp .env.example .env   # preencha os segredos (vêm vazios; o compose não sobe sem eles)
docker compose up -d
```

Gere cada segredo com `openssl rand -hex 24`. O `.env` não vai para o git.

**Senha do admin do Keycloak.** `KEYCLOAK_ADMIN_PASSWORD` só vira a senha do admin no primeiro start com banco vazio. Se você a trocar no console do Keycloak, atualize o `.env` junto: o `keycloak-config-cli` autentica com esse valor e, se ele estiver defasado, sai com erro 401 e o realm versionado não é aplicado.

**Testes do backend exigem Docker.** `./mvnw test` sobe um `mysql:8.4` via Testcontainers (inclusive `@SpringBootTest` e os testes dos scripts de init). Sem daemon Docker os testes falham de propósito, em vez de serem pulados, porque cobrem a linha de base de segurança (AD-16).

O compose sobe o MySQL, o Keycloak (porta 8180, só no localhost) e, por último, o `keycloak-config-cli`, que aplica o realm de `docker/keycloak/realm-finance.json` e termina. Sobe também o nginx do front (porta 3000, só no localhost), que responde 404 até o primeiro build (ver *Front*).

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

## Operação: uso real, desenvolvimento, atualização e backup (história 1.12)

Dois bancos no mesmo MySQL: `personal_finance` (uso real) e `personal_finance_dev` (desenvolvimento). O usuário da aplicação só tem privilégios nesses dois (confira com `SHOW GRANTS FOR 'finance'@'%'`); o banco `personal_finance_dev` é criado pelo `01-finance-user.sh`, que num volume já existente roda uma vez com o `docker exec` da seção acima. O Keycloak é o mesmo nos dois.

| Script | Para quê |
| --- | --- |
| `scripts/iniciar.sh` | Uso real: sobe o compose e o jar empacotado (sem devtools) em `personal_finance`, com fuso `America/Sao_Paulo`. Depois de reiniciar o computador, a subida é manual. Log em `~/.local/state/personal-finance/logs`, um arquivo por subida do backend, apagados depois de 30 dias. |
| `scripts/parar.sh` | Para o backend do uso real (os containers seguem no ar). Faça antes do `dev.sh` ou de restaurar um backup à mão. |
| `scripts/dev.sh` | Desenvolvimento: `./mvnw spring-boot:run` em `personal_finance_dev`. Importações de teste só aqui. O backend recusa subir com o devtools apontando para `personal_finance`. |
| `scripts/atualizar.sh` | Parar o backend, backup, `git pull`, `mvnw package`, build do front (`--no-web-resources-cdn`, com `API_BASE_URL` e `OWNER_DISPLAY_NAME`), subir. Se o `git pull` falhar, só religa a versão atual; se o build ou a subida falharem, restaura o backup do início e volta ao commit anterior. Exige árvore limpa. |
| `scripts/backup.sh fechamento\|atualizacao` | `mysqldump --single-transaction` de `personal_finance` e `keycloak` juntos, em `~/personal-finance-backup/`. Guarda os 12 últimos de fechamento e os 5 últimos de atualização. |
| `scripts/testar-restauracao.sh` | Restaura o dump mais recente num MySQL descartável e roda o Liquibase `validate` e `status`. |

Rotina: `backup.sh fechamento` e `testar-restauracao.sh` no fechamento de cada mês; o `atualizar.sh` já faz o backup de atualização. O `status` do Liquibase lista changesets ainda não aplicados: num backup feito antes de uma atualização isso é esperado.

**Cópia fora do computador.** Defina `BACKUP_EXTERNAL_DIR` no `.env` (disco externo ou pasta da nuvem): o `backup.sh` grava ali uma cópia `.gpg`, criptografada com `gpg --symmetric` (a frase-senha é pedida na hora; guarde-a fora do computador). Para abrir: `gpg --decrypt arquivo.sql.gz.gpg > arquivo.sql.gz`. Nunca copie o diretório de dados do MySQL com ele ligado.

**Restaurar à mão** (por exemplo, o disco morreu): com o compose de pé e o backend parado (`scripts/parar.sh`), `gzip -dc ~/personal-finance-backup/<arquivo>.sql.gz | docker exec -i personal-finance-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot'`, com o Keycloak parado (`docker stop personal-finance-keycloak`) e religado depois. O dump apaga e recria os dois bancos. O dump não leva o `.env` (senhas do MySQL, `KEYCLOAK_CLIENT_SECRET`): guarde uma cópia dele fora do computador, junto da frase-senha da cópia `.gpg`.

## Entrar pelo backend (história 1.2)

Com o ambiente de pé (`docker compose up -d`) e o `.env` completo, incluindo `KEYCLOAK_CLIENT_SECRET` e `APP_SECURITY_BOOTSTRAP_USERNAME` (o username do Keycloak do primeiro usuário, que o backend vincula no primeiro login; se estiver vazio ou ainda for `change-me-username`, o backend não sobe):

```bash
cd backend && ./mvnw spring-boot:run
```

Crie o usuário no console do Keycloak (`http://localhost:8180`, realm `finance`, perfil `titular`), abra `http://localhost:8383/oauth2/authorization/keycloak`, entre, e depois abra `http://localhost:8383/api/me`: devolve o seu usuário, as suas `permissions` e o `csrfToken`, que vai no header `X-XSRF-TOKEN` de todo POST, PUT, PATCH e DELETE. Depois do login o navegador volta para `http://localhost:3000`, o front.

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

## Front

Flutter 3.50.3. O nginx do compose serve `frontend/build/web` em `http://localhost:3000`:

```bash
docker compose up -d
scripts/build-web.sh
```

O script roda `flutter build web --no-web-resources-cdn` com o `OWNER_DISPLAY_NAME` do `.env` e depois `scripts/verificar-build-web.sh`. Esse nome é o citado na tela de login (`Peça ao <nome> para liberar.`) e no Início sem contas (`Fale com o <nome>.`); vazio, o texto diz "titular". Só essa variável sai do `.env`.

Com o backend de pé, abra `http://localhost:3000` (sempre `localhost`): sem sessão, o app leva ao login do Keycloak e volta com o menu e o seu nome. Um novo build aparece ao recarregar a página, sem reiniciar o nginx. Outra URL de backend entra no build com `scripts/build-web.sh --dart-define=API_BASE_URL=...` (padrão `http://localhost:8383`, igual a `app.backend-url`); nesse caso a verificação abaixo reprova a URL nova até ela entrar na lista de permitidos.

**`--no-web-resources-cdn` é obrigatório**: sem ele o CanvasKit vem da internet. As fontes também são do próprio app.

**Desenvolvimento.** O `flutter run` usa a mesma porta 3000 (a única origem que o backend aceita), então pare o nginx antes:

```bash
docker compose stop frontend
cd frontend
flutter run -d web-server --web-hostname localhost --web-port 3000 --no-web-resources-cdn
```

Para voltar ao nginx: `docker compose start frontend`.

**Verificação do build.** `scripts/verificar-build-web.sh` reprova toda ocorrência de `http://`, `https://`, `ws://`, `wss://`, `gstatic` ou `googleapis` em `build/web` que não esteja em `scripts/build-web-permitidos.txt`, e confere que o CanvasKit e as fontes são locais. Depois de trocar a versão do Flutter ou de um pacote, `scripts/verificar-build-web.sh --listar` mostra as ocorrências atuais; confira cada linha nova antes de copiá-la para a lista. Ele não cobre URL relativa ao protocolo (`//host`) nem URL montada por partes no Dart (`Uri.https('host', ...)` ou `Uri(scheme: ..., host: ...)`, que deixam só o host no build): a prova final é abrir o app com a rede desligada e não ver requisição fora de `localhost`.

**Sessão.** Ela dura 30 minutos sem requisição ao backend. Aos 28, o app abre o aviso "Sua sessão expira em 2 minutos"; só "Continuar" o fecha, com um `GET /api/me`. O app não chama o backend sozinho: se o aviso ficar aberto além do prazo, "Continuar" leva ao login. Quando a sessão expira, o app guarda a tela atual (só o caminho, no `sessionStorage`) e volta a ela depois do login; o que não foi salvo se perde. "Sair" fica no menu do usuário, no pé do menu lateral. Se outra aba sair e entrar com outro usuário, a aba antiga não repete nada em nome dele: na primeira gravação recusada, ou no "Continuar", ela recarrega.

**Testes.** `flutter test` roda na VM e pula o que só existe no Chrome: o cliente HTTP do navegador (o cookie de sessão indo ao backend) e a navegação de página. O script roda `flutter analyze` e as duas suítes:

```bash
scripts/testar-front.sh
```

### Conferência manual no navegador

A inicialização do app e o login de ponta a ponta não têm teste automatizado (o teste no navegador está adiado, AD-11). Confira ao mexer em `frontend/lib/main.dart`, nas rotas, no login ou no nginx, com o build servido pelo nginx e o backend de pé, sempre em `http://localhost:3000`, com as ferramentas do desenvolvedor abertas na aba *Network*:

1. **Login.** Numa janela anônima, abra o app: ele leva ao Keycloak e volta com o menu e o seu nome. Confira nos temas claro e escuro do sistema, sem requisição fora de `localhost`. A aba mostra o ícone do app e o título `Início · Controle Financeiro`.
2. **Link direto.** Com a sessão aberta, abra `http://localhost:3000/cadastros` e recarregue (F5): a tela é Cadastros, e não o Início.
3. **Volta com erro.** Abra `http://localhost:3000/?login-erro=x`: aparece "Não foi possível entrar. Tente de novo." e nenhuma chamada a `/api/me`. Com `?login-erro=usuario-nao-cadastrado` e `?login-erro=usuario-inativo`, aparece a mensagem de cada motivo, com o nome do `.env`.
4. **Leitor de tela.** No console, `document.querySelectorAll('flt-semantics').length` é maior que zero.
5. **Backend parado.** Pare o backend e recarregue: aparece a mesma mensagem. "Entrar" leva à página de erro do navegador, e o Voltar retorna ao app.
6. **Sessão expirada.** Em `/cadastros`, reinicie o backend (a sessão é em memória) e recarregue: o app vai ao Keycloak e, depois do login, volta a `/cadastros`.
7. **Sair.** Menu do usuário → "Sair": há um `POST /api/logout` com o header `X-XSRF-TOKEN` e resposta 204, e o app pede a senha de novo.
8. **Aviso de sessão.** Deixe o app parado por 28 minutos: o aviso abre, sem nenhuma requisição na aba *Network*. "Continuar" faz um único `GET /api/me`.

### Membros e o acesso de outra pessoa (história 1.9)

Com o backend e o nginx de pé, e um segundo usuário criado no console do Keycloak (aqui `familiar-teste`, com o perfil `familiar`):

1. **O seu membro.** Entre como `titular`, abra Cadastros → Membros e crie o seu membro com o seu username em "Login no app": o cabeçalho passa a mostrar o nome do membro, sem novo login.
2. **Liberar.** Crie outro membro com o login `familiar-teste`. Numa janela anônima, entre com esse usuário: o app abre com o nome do membro e sem Cadastros no menu.
3. **Retirar.** De volta ao `titular`, edite o membro, apague o login e salve. A sessão já aberta continua valendo; depois de "Sair", o próximo login mostra "Seu acesso está desativado".
4. **Repor.** Informe de novo `familiar-teste` no mesmo membro. Outro username é recusado, porque a pessoa já entrou.
5. **Desativar.** Desligue "Ativo": a lista mostra "Desativado". Isso não mexe no login.

O login de quem já entrou fica preso ao membro: não dá para trocá-lo nem passá-lo a outro. Confira o membro antes de informar um login que já foi usado, inclusive o seu.

### Contas e cartões (história 1.10)

Com o backend e o nginx de pé, entre como `titular` e abra Cadastros → Contas e cartões:

1. **Conta corrente.** Crie a conta com a agência e conta como o extrato imprime e marque os dois formatos do Itaú.
2. **Cartão.** Crie o cartão de crédito com o formato da fatura, fechamento, vencimento, limite, a conta corrente como pagadora e um plástico em "+ Cartão".
3. **Dinheiro vivo e reserva.** Crie uma conta de cada tipo; o formulário mostra só os campos do tipo.
4. **Duas abas.** Abra a edição da mesma conta em duas abas. Salve numa, salve na outra: aparece "Os dados mudaram; recarregue a tela." e "Recarregar" traz o que foi gravado.
5. **Desativar.** Desligue "Ativa": a lista mostra "Desativada", e o `GET /api/accounts?active=true` não traz a conta.

O tipo da conta não muda depois de criada. Remover um cartão apaga o registro dele.

### Início vazio (história 1.11)

Com o backend e o nginx de pé. Os itens 1 e 2 (sem conta) só valem num banco sem nenhuma conta ativa (nenhuma cadastrada ou todas desativadas em Cadastros):

1. **Sem conta.** Entre como `titular`: o Início mostra "Nenhuma importação ainda" e os dois passos, com o passo 2 indisponível.
2. **Sem conta, `familiar`.** Numa janela anônima, entre como `familiar-teste` (criado e liberado pelo roteiro de Membros, acima): só "As contas ainda não foram cadastradas. Fale com o <nome>." (o `OWNER_DISPLAY_NAME`; vazio, "titular"), sem passos.
3. **Criar a conta.** De volta ao `titular`, o botão do passo 1 leva a Cadastros. Crie uma conta e volte ao Início pelo menu: o passo 1 aparece com "✓" e o passo 2, "Importar", em destaque, sem botão.
4. **Com conta, `familiar`.** Recarregue a janela anônima: o título e a mensagem do topo, sem passos.
5. **Teclado e janela estreita.** O Tab chega ao botão do passo 1 depois do menu e Enter abre Cadastros. Com a janela abaixo de 600 de largura, os passos ficam empilhados.

## Primeira entrega no uso real (história 1.14)

Roteiro da J0 no banco `personal_finance`, feito uma vez, com o código já na `main`. Rode tudo na raiz do projeto.

**1. Preparar.** O `.env` precisa estar completo, com `APP_SECURITY_BOOTSTRAP_USERNAME` igual ao username que o titular vai usar no Keycloak. Suba o compose e confira os privilégios do usuário da aplicação:

```bash
git switch main && git pull --ff-only
docker compose up -d --wait mysql   # espera o MySQL aceitar conexões
docker compose up -d
echo "SHOW GRANTS FOR 'finance'@'%'" | docker exec -i personal-finance-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot'
```

A lista deve citar só `personal_finance` e `personal_finance_dev` (além do `USAGE`). Se aparecer `ALL PRIVILEGES ON *.*`, ou faltar o `personal_finance_dev`, o volume é antigo: rode `docker exec personal-finance-mysql /docker-entrypoint-initdb.d/01-finance-user.sh` (ver *Volume do MySQL já existente*).

**2. Conferir se o banco real está limpo.** Um volume usado antes da separação entre `personal_finance` e `personal_finance_dev` pode ter cadastros de teste. Num banco que ainda não recebeu o app, as tabelas não existem, e isso também serve.

```bash
echo "SELECT username FROM app_user; SELECT name FROM household_member; SELECT name FROM account" | docker exec -i personal-finance-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot personal_finance'
```

Se houver dados de teste, decida o que fazer antes de seguir e não apague nada sem um `scripts/backup.sh fechamento` antes (o tipo `atualizacao` guarda só os 5 últimos, e cada `atualizar.sh` gera mais um). Com `app_user` preenchido, o `APP_SECURITY_BOOTSTRAP_USERNAME` não vale: o titular só entra se o username dele já estiver na lista.

**3. Entregar.** Antes, encerre o `scripts/dev.sh` e qualquer backend aberto à mão (Ctrl+C no terminal dele; o `parar.sh` não os encerra). Com a porta 8383 ocupada, o script pode anunciar sucesso com o app de desenvolvimento respondendo, e os cadastros iriam para `personal_finance_dev`. Depois, `scripts/atualizar.sh` faz o backup, constrói o backend e o front e sobe o app. Confira: o script termina em `Atualizado: ...` com o caminho do backup, `curl http://127.0.0.1:8383/actuator/health` responde `UP` e `http://localhost:3000` abre o login.

**4. Criar os usuários no Keycloak.** Em `http://localhost:8180`, entre com o admin e escolha o realm `finance`. Para cada pessoa: *Users* → *Add user* (username, e-mail, nome e sobrenome) → *Credentials* → *Set password* (com *Temporary* desligado) → *Role mapping* → *Assign role*, filtrando pelos roles do client `finance-bff`. Se o usuário já existir (criado em testes anteriores), não o crie de novo: confira a senha e se ele tem, dos roles do `finance-bff`, só o da tabela (um `titular` que sobrou de testes daria à Thaisa permissão de gravar).

| Pessoa | Username | Role |
| --- | --- | --- |
| Titular | o do `APP_SECURITY_BOOTSTRAP_USERNAME` | `titular` |
| Thaisa | o que o titular vai informar em "Login no app" | `familiar` |

**5. Cadastrar (titular).** Entre em `http://localhost:3000`, abra Cadastros e crie os membros (o seu com o seu login, o da Thaisa com o login dela), e as contas:

- **Conta corrente:** agência e conta como o extrato imprime, com os dois formatos do Itaú.
- **Dinheiro vivo:** só o nome.
- **Cartões:** formato da fatura, fechamento, vencimento, limite, a conta corrente como pagadora e os plásticos em "+ Cartão".

Confira antes de salvar: o tipo da conta não muda depois, e o login de quem já entrou fica preso ao membro.

**6. Conferir o acesso da Thaisa.** Numa janela anônima, entre com o usuário dela: o app abre com o nome dela, sem Cadastros nem Configurações no menu, e `http://localhost:3000/cadastros` mostra Acesso negado.

**7. Conferir sem rede.** Desligue a rede do computador, abra a aba *Network* das ferramentas do desenvolvedor, ligue *Preserve log* (sem isso o redirecionamento do login limpa a lista) e *Disable cache*, abra o app, entre e navegue: nenhuma requisição pode sair de `localhost`. No fim, religue a rede.
