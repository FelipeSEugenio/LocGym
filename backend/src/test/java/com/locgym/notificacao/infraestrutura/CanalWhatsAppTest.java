package com.locgym.notificacao.infraestrutura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.locgym.notificacao.aplicacao.FalhaDeEnvio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class CanalWhatsAppTest {

    static final WhatsAppPropriedades PROPS = new WhatsAppPropriedades("segredo", "12345", "locgym_aviso", "pt_BR",
            "https://graph.exemplo.test/v21.0");

    MockRestServiceServer servidor;
    CanalWhatsApp canal;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder().baseUrl(PROPS.urlBase());
        servidor = MockRestServiceServer.bindTo(builder).build();
        canal = new CanalWhatsApp(builder.build(), PROPS);
    }

    @Test
    void enviaTemplateComOTextoComoParametro() {
        servidor.expect(requestTo("https://graph.exemplo.test/v21.0/12345/messages"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer segredo"))
                .andExpect(jsonPath("$.messaging_product").value("whatsapp"))
                .andExpect(jsonPath("$.to").value("5511987654321"))
                .andExpect(jsonPath("$.type").value("template"))
                .andExpect(jsonPath("$.template.name").value("locgym_aviso"))
                .andExpect(jsonPath("$.template.language.code").value("pt_BR"))
                .andExpect(jsonPath("$.template.components[0].type").value("body"))
                .andExpect(jsonPath("$.template.components[0].parameters[0].text").value("Olá, Ana!"))
                .andRespond(withSuccess("{\"messages\":[{\"id\":\"wamid.1\"}]}", MediaType.APPLICATION_JSON));

        canal.enviar("+5511987654321", "Olá, Ana!");

        servidor.verify();
    }

    @Test
    void erro4xxEhDefinitivo() {
        servidor.expect(requestTo("https://graph.exemplo.test/v21.0/12345/messages"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"Recipient phone number not in allowed list\"}}"));

        assertThatThrownBy(() -> canal.enviar("+5511987654321", "x"))
                .isInstanceOfSatisfying(FalhaDeEnvio.class, f -> {
                    assertThat(f.definitiva()).isTrue();
                    assertThat(f.getMessage()).contains("400").contains("Recipient phone number");
                });
    }

    @Test
    void limiteDeTaxaE5xxSaoTemporarios() {
        servidor.expect(requestTo("https://graph.exemplo.test/v21.0/12345/messages"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        servidor.expect(requestTo("https://graph.exemplo.test/v21.0/12345/messages"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> canal.enviar("+5511987654321", "x"))
                .isInstanceOfSatisfying(FalhaDeEnvio.class, f -> assertThat(f.definitiva()).isFalse());
        assertThatThrownBy(() -> canal.enviar("+5511987654321", "x"))
                .isInstanceOfSatisfying(FalhaDeEnvio.class, f -> assertThat(f.definitiva()).isFalse());
    }
}
