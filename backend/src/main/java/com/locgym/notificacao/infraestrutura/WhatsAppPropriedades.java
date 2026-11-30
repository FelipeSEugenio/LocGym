package com.locgym.notificacao.infraestrutura;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * WhatsApp Cloud API (Meta). Sem {@code token}, os avisos externos vão para o log (nada sai de verdade).
 * {@code template}: mensagem de template aprovada na Meta, com um parâmetro de texto no corpo.
 */
@ConfigurationProperties("locgym.notificacao.whatsapp")
record WhatsAppPropriedades(String token, String phoneId, @DefaultValue("locgym_aviso") String template,
                            @DefaultValue("pt_BR") String idioma,
                            @DefaultValue("https://graph.facebook.com/v21.0") String urlBase) {

    boolean configurado() {
        return token != null && !token.isBlank() && phoneId != null && !phoneId.isBlank();
    }
}
