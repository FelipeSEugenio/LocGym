package com.locgym.demo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Carrega as academias de demonstração na subida da aplicação, uma única vez: se a Tatame Norte já existe, não faz
 * nada (reinícios do compose não duplicam dados). Roda com o usuário da aplicação, sob RLS.
 */
@Component
@Profile("demo")
public class CargaDemo {

    public static final UUID TATAME_NORTE = UUID.fromString("00000000-0000-4000-8000-000000000001");
    public static final UUID EQUIPE_LITORAL = UUID.fromString("00000000-0000-4000-8000-000000000002");
    /** Senha pública de todos os usuários de demonstração (documentada no README). */
    public static final String SENHA = "demo1234";

    private static final Logger log = LoggerFactory.getLogger(CargaDemo.class);
    private static final String SCRIPT = "db/demo/carga.sql";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public CargaDemo(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void aoIniciar() {
        if (carregar()) {
            log.info("Dados de demonstração carregados (logins e senha pública no README)");
        } else {
            log.info("Dados de demonstração já presentes; nada a carregar");
        }
    }

    /** @return {@code false} se a demo já estava carregada */
    public boolean carregar() {
        return Boolean.TRUE.equals(tx.execute(status -> {
            Boolean existe = jdbc.queryForObject("select exists (select 1 from academia where id = ?)", Boolean.class,
                    TATAME_NORTE);
            if (Boolean.TRUE.equals(existe)) {
                return false;
            }
            executarCarga();
            return true;
        }));
    }

    /** Roda o script de carga na transação corrente (usado também pelo reset, depois da limpeza). */
    void executarCarga() {
        jdbc.execute(recurso(SCRIPT).replace("${senha_hash}", new BCryptPasswordEncoder().encode(SENHA)));
    }

    static String recurso(String caminho) {
        try {
            return new ClassPathResource(caminho).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Script de demonstração não encontrado: " + caminho, e);
        }
    }
}
