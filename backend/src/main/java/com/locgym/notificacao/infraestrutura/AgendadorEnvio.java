package com.locgym.notificacao.infraestrutura;

import com.locgym.notificacao.aplicacao.ServicoEnvio;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Envia os avisos pendentes a cada 30 s, em uma instância por vez. Desligável (testes). */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "locgym.notificacao.envio-habilitado", havingValue = "true", matchIfMissing = true)
class AgendadorEnvio {

    private final ServicoEnvio envio;

    AgendadorEnvio(ServicoEnvio envio) {
        this.envio = envio;
    }

    @Scheduled(initialDelayString = "${locgym.notificacao.intervalo-envio-ms:30000}",
            fixedDelayString = "${locgym.notificacao.intervalo-envio-ms:30000}")
    @SchedulerLock(name = "envio-notificacoes", lockAtMostFor = "10m")
    void enviar() {
        envio.enviarPendentes();
    }
}
