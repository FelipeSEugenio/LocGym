package com.locgym.notificacao.infraestrutura;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/** Erro inesperado (ex.: banco fora): 5 novas tentativas, 2 s entre elas; depois o registro é logado e pulado. */
@Configuration
class ConsumidorConfig {

    @Bean
    DefaultErrorHandler tratadorDeErrosDoConsumidor() {
        return new DefaultErrorHandler(new FixedBackOff(2_000L, 5));
    }
}
