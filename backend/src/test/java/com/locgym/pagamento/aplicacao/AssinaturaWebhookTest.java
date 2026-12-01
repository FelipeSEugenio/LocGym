package com.locgym.pagamento.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AssinaturaWebhookTest {

    final AssinaturaWebhook assinatura = new AssinaturaWebhook("segredo-de-teste-com-mais-de-32-caracteres");

    @Test
    void assinaEValidaOCorpo() {
        String corpo = "{\"idExterno\":\"X\",\"status\":\"PAGO\"}";
        String a = assinatura.assinar(corpo);
        assertThat(a).startsWith("sha256=").hasSize(7 + 64);
        assertThat(assinatura.valida(corpo, a)).isTrue();
    }

    @Test
    void rejeitaCorpoAlteradoOutroSegredoEAusente() {
        String corpo = "{\"idExterno\":\"X\"}";
        String a = assinatura.assinar(corpo);
        assertThat(assinatura.valida(corpo + " ", a)).isFalse();
        assertThat(new AssinaturaWebhook("outro-segredo-com-mais-de-32-caracteres!!").valida(corpo, a)).isFalse();
        assertThat(assinatura.valida(corpo, null)).isFalse();
        assertThat(assinatura.valida(corpo, "sha256=zz")).isFalse();
    }
}
