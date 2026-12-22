#!/usr/bin/env bash
# Backup dos dois bancos (personal_finance e keycloak), no mesmo instante (AD-19).
#
# Uso: backup.sh fechamento|atualizacao
#   fechamento  no fim de cada mês; guarda os 12 últimos
#   atualizacao antes de cada atualização (o atualizar.sh chama); guarda os 5 últimos
#
# Sai em ~/personal-finance-backup/<tipo>-AAAAMMDD-HHMMSS.sql.gz (fora do repositório).
# Com BACKUP_EXTERNAL_DIR no .env (disco externo ou pasta da nuvem), também grava lá uma cópia
# criptografada com `gpg --symmetric` (<arquivo>.gpg); a frase-senha é pedida na hora.
# Nunca copia o diretório de dados do MySQL com ele ligado.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib/operacao.sh"

tipo=${1:-}
case $tipo in
  fechamento) manter=12 ;;
  atualizacao) manter=5 ;;
  *) erro "uso: backup.sh fechamento|atualizacao"; exit 2 ;;
esac

exigir_mysql
mkdir -p "$backup_dir"
chmod 700 "$backup_dir"
arquivo=$backup_dir/$tipo-$(date +%Y%m%d-%H%M%S).sql.gz
umask 077
dump_bancos "$arquivo" || { erro "o dump falhou; nenhum arquivo foi gravado."; exit 1; }
info "Backup gravado: $arquivo"

# Retenção: só os mais recentes de cada tipo (o nome tem data e hora, então a ordem do nome é a do tempo).
mapfile -t antigos < <(ls -1 "$backup_dir"/"$tipo"-*.sql.gz | sort -r | tail -n +"$((manter + 1))")
for antigo in "${antigos[@]}"; do
  rm -f -- "$antigo"
  info "Removido pela retenção ($manter de $tipo): $antigo"
done

externo=$(env_get BACKUP_EXTERNAL_DIR)
if [[ -n $externo ]]; then
  if [[ -d $externo ]]; then
    gpg --symmetric --cipher-algo AES256 --output "$externo/$(basename "$arquivo").gpg" "$arquivo"
    info "Cópia criptografada: $externo/$(basename "$arquivo").gpg"
  else
    aviso "BACKUP_EXTERNAL_DIR ($externo) não existe; só a cópia local foi feita."
  fi
fi
