package com.locgym.notificacao.infraestrutura;

import com.locgym.notificacao.aplicacao.CanalNotificacao;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Escolhe o canal externo: WhatsApp Cloud API se houver token e phone id; senão, log. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WhatsAppPropriedades.class)
class CanalConfig {

    private static final Logger log = LoggerFactory.getLogger(CanalConfig.class);

    @Bean
    CanalNotificacao canalNotificacao(WhatsAppPropriedades props) {
        if (!props.configurado()) {
            log.info("WhatsApp não configurado (locgym.notificacao.whatsapp.token/phone-id): avisos externos vão para o log");
            return new CanalLog();
        }
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(5));
        fabrica.setReadTimeout(Duration.ofSeconds(10));
        return new CanalWhatsApp(RestClient.builder().baseUrl(props.urlBase()).requestFactory(fabrica).build(), props);
    }
}
