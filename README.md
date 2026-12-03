# Controle financeiro pessoal

O aplicativo abre no navegador e consulta as fontes do perfil local. O Spring Boot serve a interface Flutter Web e a API na mesma origem. O Liquibase prepara o banco MySQL na primeira inicialização.

## Executar localmente

Com Docker Engine e Docker Compose instalados, execute o comando abaixo na raiz do repositório.

```sh
docker compose up --build -d
```

A primeira compilação baixa os SDKs e as dependências. Acompanhe a inicialização com `docker compose logs -f app`. Após a mensagem de inicialização do Spring Boot, abra [http://127.0.0.1:8080](http://127.0.0.1:8080) e selecione **Fontes**. Com o volume novo, a tela mostra **Nenhuma fonte cadastrada**. A interface e a API exigem o endereço `127.0.0.1` com a porta publicada.

| Configuração local | Padrão |
| --- | --- |
| `APP_PORT` | `8080` |
| Banco de dados | `controle_financeiro` |
| Usuário do aplicativo | `controle` |
| `MYSQL_PASSWORD` | `controle-local` |
| `MYSQL_ROOT_PASSWORD` | `admin-controle-local` |

Para alterar a porta ou definir senhas próprias, configure as variáveis em um arquivo `.env` na raiz antes do primeiro uso. O MySQL cria os usuários durante a inicialização do volume. Alterar as variáveis em um volume existente exige trocar as senhas dos usuários também no MySQL.

O app publica a porta apenas em loopback. O MySQL usa uma rede privada do Compose e guarda os dados em um volume nomeado. Use `docker compose down` para parar a instalação mantendo o volume.

## Verificar com uma base isolada

Use outro nome de projeto e outra porta para criar um volume e redes próprios. Execute os comandos a seguir no mesmo terminal.

```sh
export APP_PORT=18080
docker compose -p controle-financeiro-teste config --quiet
docker compose -p controle-financeiro-teste up --build -d
docker compose -p controle-financeiro-teste logs -f app
```

Abra [http://127.0.0.1:18080](http://127.0.0.1:18080), navegue para **Fontes** e confira o estado vazio. Nas ferramentas de rede do navegador, a requisição `GET /api/v1/fontes` deve retornar `200` e `[]`. Insira uma fonte fictícia no banco de teste e recarregue a página.

```sh
docker compose -p controle-financeiro-teste exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' <<'SQL'
INSERT INTO fonte (perfil_id, instituicao, tipo, apelido, ativa_desde)
VALUES (1, 'Banco de Teste', 'CONTA', 'Conta fictícia', '2026-01-01');
SQL
```

A API e a tela devem mostrar **Conta fictícia**. Para verificar a recuperação, pare somente o MySQL, recarregue a tela e aguarde a mensagem de falha. Inicie o MySQL e selecione **Tentar novamente**.

```sh
docker compose -p controle-financeiro-teste stop mysql
# Abra Fontes e aguarde a mensagem de falha.
docker compose -p controle-financeiro-teste start mysql
```

Confira a porta em `docker compose -p controle-financeiro-teste ps` e a rede privada com o comando abaixo. O app deve publicar `127.0.0.1:18080`. A rede de dados deve ser interna e a lista de portas publicadas do MySQL deve estar vazia.

```sh
docker network inspect --format '{{.Internal}}' controle-financeiro-teste_dados
docker inspect --format '{{json .HostConfig.PortBindings}}' \
  "$(docker compose -p controle-financeiro-teste ps -q mysql)"
```

Extraia o histórico de migrações do Liquibase antes e depois de reiniciar somente o app. Após o segundo início, confirme no navegador que a consulta voltou a responder. O `diff` deve terminar sem diferenças.

```sh
verificacao_dir=$(mktemp -d)
historico_liquibase() {
  docker compose -p controle-financeiro-teste exec -T mysql sh -c \
    'MYSQL_PWD="$MYSQL_PASSWORD" mysql --batch -u "$MYSQL_USER" "$MYSQL_DATABASE" -e "SELECT * FROM DATABASECHANGELOG ORDER BY ORDEREXECUTED"'
}

historico_liquibase > "$verificacao_dir/antes.tsv"
docker compose -p controle-financeiro-teste restart app
# Aguarde o app responder novamente.
historico_liquibase > "$verificacao_dir/depois.tsv"
diff -u "$verificacao_dir/antes.tsv" "$verificacao_dir/depois.tsv"
```
