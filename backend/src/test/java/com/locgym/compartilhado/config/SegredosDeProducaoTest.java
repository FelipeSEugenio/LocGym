package com.locgym.compartilhado.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class SegredosDeProducaoTest {

    static MockEnvironment completo() {
        return new MockEnvironment()
                .withProperty("locgym.jwt.chave-privada", "-----BEGIN PRIVATE KEY-----...")
                .withProperty("locgym.checkin.chave-qr", "c2VncmVkby1kby1xci1jb20tMzItYnl0ZXMtYWJjZGVm")
                .withProperty("locgym.pagamento.segredo-webhook", "segredo-do-webhook-com-mais-de-32-caracteres")
                .withProperty("spring.datasource.password", "senha-forte-do-banco");
    }

    @Test
    void comTodosOsSegredosSobe() {
        assertThat(SegredosDeProducao.problemas(completo())).isEmpty();
    }

    @Test
    void prodSemSegredosFalhaListandoTodos() {
        var env = new MockEnvironment().withProperty("spring.datasource.password", "senha-forte-do-banco");
        assertThat(SegredosDeProducao.problemas(env))
                .containsExactly("JWT_CHAVE_PRIVADA", "CHECKIN_CHAVE_QR", "GATEWAY_SEGREDO_WEBHOOK");
        assertThatThrownBy(() -> new SegredosDeProducao(env).verificar())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_CHAVE_PRIVADA").hasMessageContaining("GATEWAY_SEGREDO_WEBHOOK");
    }

    @Test
    void prodComSenhaPadraoDoBancoFalha() {
        var env = completo().withProperty("spring.datasource.password", "locgym_app");
        assertThat(SegredosDeProducao.problemas(env)).containsExactly("DB_APP_PASSWORD (valor padrão)");
    }

    @Test
    void segredoEmBrancoContaComoAusente() {
        var env = completo().withProperty("locgym.checkin.chave-qr", "   ");
        assertThat(SegredosDeProducao.problemas(env)).containsExactly("CHECKIN_CHAVE_QR");
    }
}
