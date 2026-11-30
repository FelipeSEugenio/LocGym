package com.locgym.notificacao.infraestrutura;

import com.locgym.notificacao.aplicacao.CanalNotificacao;
import com.locgym.notificacao.aplicacao.FalhaDeEnvio;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Envio pela WhatsApp Cloud API: {@code POST /{phoneId}/messages} com mensagem de template (a Meta só permite
 * texto livre dentro da janela de 24 h de conversa). 4xx é definitivo, exceto 429 (limite de taxa).
 */
class CanalWhatsApp implements CanalNotificacao {

    private final RestClient http;
    private final WhatsAppPropriedades props;

    CanalWhatsApp(RestClient http, WhatsAppPropriedades props) {
        this.http = http;
        this.props = props;
    }

    @Override
    public void enviar(String destino, String texto) {
        Map<String, Object> corpo = Map.of(
                "messaging_product", "whatsapp",
                "to", destino.replace("+", ""),
                "type", "template",
                "template", Map.of(
                        "name", props.template(),
                        "language", Map.of("code", props.idioma()),
                        "components", List.of(Map.of("type", "body",
                                "parameters", List.of(Map.of("type", "text", "text", texto))))));
        try {
            http.post().uri("/{phoneId}/messages", props.phoneId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + props.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(corpo)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            boolean definitiva = e.getStatusCode().is4xxClientError() && status != 429;
            throw new FalhaDeEnvio("WhatsApp " + status + ": " + e.getResponseBodyAsString(), definitiva, e);
        } catch (RestClientException e) {
            throw new FalhaDeEnvio("WhatsApp indisponível: " + e.getMessage(), false, e);
        }
    }
}
