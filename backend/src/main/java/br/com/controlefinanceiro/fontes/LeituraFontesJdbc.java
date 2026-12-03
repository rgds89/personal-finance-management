package br.com.controlefinanceiro.fontes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class LeituraFontesJdbc implements LeituraFontes {

    private final JdbcClient jdbc;

    LeituraFontesJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Fonte> listarPorPerfil(long perfilId) {
        return jdbc.sql("""
                SELECT id, instituicao, tipo, apelido, ativa_desde, ativa_ate, ultima_atualizacao_em
                FROM fonte
                WHERE perfil_id = :perfilId
                ORDER BY apelido, id
                """)
                .param("perfilId", perfilId)
                .query((linha, numero) -> {
                    var atualizacao = linha.getObject("ultima_atualizacao_em", LocalDateTime.class);
                    return new Fonte(
                            linha.getLong("id"),
                            linha.getString("instituicao"),
                            linha.getString("tipo"),
                            linha.getString("apelido"),
                            linha.getObject("ativa_desde", LocalDate.class),
                            linha.getObject("ativa_ate", LocalDate.class),
                            atualizacao == null ? null : atualizacao.toInstant(ZoneOffset.UTC));
                })
                .list();
    }
}
