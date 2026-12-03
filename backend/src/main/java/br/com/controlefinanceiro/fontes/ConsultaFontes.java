package br.com.controlefinanceiro.fontes;

import java.util.List;

import org.springframework.stereotype.Service;

@Service
class ConsultaFontes {

    private static final long PERFIL_LOCAL = 1;

    private final LeituraFontes fontes;

    ConsultaFontes(LeituraFontes fontes) {
        this.fontes = fontes;
    }

    List<Fonte> listar() {
        return fontes.listarPorPerfil(PERFIL_LOCAL);
    }
}
