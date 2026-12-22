#!/usr/bin/env bash
# Sobe o uso real (AD-19): o compose (MySQL, Keycloak, nginx) e o jar empacotado do backend, sem devtools,
# no banco personal_finance, com fuso America/Sao_Paulo. Depois de reiniciar o computador a subida é manual:
# rode este script. O log fica em ~/.local/state/personal-finance/logs (um arquivo por subida; apaga os de mais de 30 dias).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib/operacao.sh"

if pid=$(backend_pid); then
  info "O backend já está rodando (pid $pid)."
  exit 0
fi

jar_do_backend >/dev/null
(cd "$raiz" && docker compose up -d)
# O compose volta antes de o MySQL aceitar conexões; sem esperar, o jar morreria na primeira conexão.
info "Esperando o MySQL..."
for _ in $(seq 1 90); do
  mysql_no_ar && break
  sleep 2
done
exigir_mysql
subir_backend
esperar_saude 180
info "Pronto: abra http://localhost:3000"
