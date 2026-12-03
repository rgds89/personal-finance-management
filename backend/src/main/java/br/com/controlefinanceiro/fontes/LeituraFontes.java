package br.com.controlefinanceiro.fontes;

import java.util.List;

interface LeituraFontes {

    List<Fonte> listarPorPerfil(long perfilId);
}
