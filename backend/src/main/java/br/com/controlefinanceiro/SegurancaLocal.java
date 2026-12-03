package br.com.controlefinanceiro;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration(proxyBeanMethods = false)
class SegurancaLocal {

    @Bean
    SecurityFilterChain seguranca(HttpSecurity http,
                                 @Value("${app.local-authority}") String autoridade) throws Exception {
        return http
                .authorizeHttpRequests(pedidos -> pedidos.anyRequest().permitAll())
                .addFilterBefore(new OrigemLocal(autoridade), CsrfFilter.class)
                .build();
    }

    private static class OrigemLocal extends OncePerRequestFilter {

        private static final Set<String> METODOS_SEGUROS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

        private final String autoridade;
        private final String autoridadeCanonica;

        OrigemLocal(String autoridade) {
            this.autoridade = autoridade;
            this.autoridadeCanonica = "127.0.0.1:80".equals(autoridade) ? "127.0.0.1" : autoridade;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta,
                                        FilterChain cadeia) throws ServletException, IOException {
            String host = pedido.getHeader("Host");
            if (!autoridade.equals(host) && !autoridadeCanonica.equals(host)) {
                resposta.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                return;
            }

            String origem = pedido.getHeader("Origin");
            if (!METODOS_SEGUROS.contains(pedido.getMethod())
                    && !("http://" + autoridade).equals(origem)
                    && !("http://" + autoridadeCanonica).equals(origem)) {
                resposta.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }

            cadeia.doFilter(pedido, resposta);
        }
    }
}
