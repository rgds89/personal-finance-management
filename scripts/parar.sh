#!/usr/bin/env bash
# Para o backend do uso real (AD-19), o que o `iniciar.sh` subiu. Os containers (MySQL, Keycloak, nginx) seguem no ar.
# Use antes de scripts/dev.sh ou de restaurar um backup à mão.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib/operacao.sh"

if backend_pid >/dev/null; then
  parar_backend
  info "Backend parado."
else
  rm -f "$pid_file"
  info "O backend do uso real não está rodando."
fi
