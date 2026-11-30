package com.locgym.pagamento.infraestrutura;

import com.locgym.pagamento.aplicacao.AssinaturaWebhook;
import java.security.SecureRandom;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Segredo do webhook em {@code locgym.pagamento.segredo-webhook}; vazio gera um temporário (só desenvolvimento). */
@Configuration(proxyBeanMethods = false)
class PagamentoOnlineConfig {

    private static final Logger log = LoggerFactory.getLogger(PagamentoOnlineConfig.class);

    @Bean
    AssinaturaWebhook assinaturaWebhook(@Value("${locgym.pagamento.segredo-webhook:}") String segredo) {
        if (segredo == null || segredo.isBlank()) {
            byte[] bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            log.warn("GATEWAY_SEGREDO_WEBHOOK vazio: usando um segredo temporário (webhooks externos não validarão)");
            return new AssinaturaWebhook(Base64.getEncoder().encodeToString(bytes));
        }
        return new AssinaturaWebhook(segredo);
    }
}
