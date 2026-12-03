package br.com.controlefinanceiro.fontes;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fontes")
class FontesController {

    private final ConsultaFontes consulta;

    FontesController(ConsultaFontes consulta) {
        this.consulta = consulta;
    }

    @GetMapping
    List<Fonte> listar() {
        return consulta.listar();
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    Map<String, String> consultaIndisponivel() {
        return Map.of("codigo", "CONSULTA_FONTES_INDISPONIVEL");
    }
}
