package br.com.controlefinanceiro.fontes;

import java.time.Instant;
import java.time.LocalDate;

record Fonte(long id, String instituicao, String tipo, String apelido, LocalDate ativaDesde,
             LocalDate ativaAte, Instant ultimaAtualizacaoEm) {
}
