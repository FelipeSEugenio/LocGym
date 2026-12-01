package com.locgym.demo;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Demo pública: volta as academias de demonstração ao estado inicial (o que visitantes mudaram some), numa única
 * transação — quem acessa durante o reset vê o antes ou o depois, nunca o meio. Agendado por
 * {@code locgym.demo.reset-cron} (desligado por padrão), em uma instância por vez.
 */
@Component
@Profile("demo")
public class ResetDemo {

    private static final Logger log = LoggerFactory.getLogger(ResetDemo.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final CargaDemo carga;

    ResetDemo(JdbcTemplate jdbc, TransactionTemplate tx, CargaDemo carga) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.carga = carga;
    }

    @Scheduled(cron = "${locgym.demo.reset-cron:-}", zone = "America/Sao_Paulo")
    @SchedulerLock(name = "reset-demo", lockAtMostFor = "15m")
    void agendado() {
        resetar();
    }

    public void resetar() {
        tx.executeWithoutResult(s -> {
            jdbc.execute(CargaDemo.recurso("db/demo/limpeza.sql"));
            carga.executarCarga();
        });
        log.info("Dados de demonstração restaurados");
    }
}
