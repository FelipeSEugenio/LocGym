package com.locgym.notificacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.locgym.compartilhado.erros.RegraVioladaException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificacaoTest {

    static final Instant AGORA = Instant.parse("2026-11-30T12:00:00Z");

    Notificacao whatsapp() {
        return Notificacao.whatsapp(UUID.randomUUID(), UUID.randomUUID(), TipoNotificacao.COBRANCA_ATRASADA, "texto",
                Optional.of("+5511987654321"), AGORA);
    }

    @Test
    void inAppNasceEnviada() {
        var n = Notificacao.inApp(UUID.randomUUID(), UUID.randomUUID(), TipoNotificacao.CHECKIN_CONFIRMADO, "oi", AGORA);
        assertThat(n.canal()).isEqualTo(Canal.IN_APP);
        assertThat(n.status()).isEqualTo(StatusNotificacao.ENVIADA);
        assertThat(n.enviadaEm()).isEqualTo(AGORA);
        assertThat(n.lidaEm()).isNull();
        n.marcarLida(AGORA.plusSeconds(5));
        assertThat(n.lidaEm()).isEqualTo(AGORA.plusSeconds(5));
    }

    @Test
    void whatsappSemTelefoneNasceDescartada() {
        var n = Notificacao.whatsapp(UUID.randomUUID(), UUID.randomUUID(), TipoNotificacao.COBRANCA_GERADA, "t",
                Optional.empty(), AGORA);
        assertThat(n.status()).isEqualTo(StatusNotificacao.DESCARTADA);
        assertThat(n.ultimoErro()).contains("Telefone");
        assertThat(n.proximaTentativa()).isNull();
    }

    @Test
    void whatsappNascePendenteParaAgora() {
        var n = whatsapp();
        assertThat(n.status()).isEqualTo(StatusNotificacao.PENDENTE);
        assertThat(n.proximaTentativa()).isEqualTo(AGORA);
        assertThat(n.destino()).isEqualTo("+5511987654321");
    }

    @Test
    void falhasReagendamComBackoffEAQuintaViraFalhou() {
        var n = whatsapp();
        Duration[] esperado = {Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2)};
        for (int i = 0; i < 4; i++) {
            n.falhar("503", false, AGORA);
            assertThat(n.status()).isEqualTo(StatusNotificacao.PENDENTE);
            assertThat(n.tentativas()).isEqualTo(i + 1);
            assertThat(n.proximaTentativa()).isEqualTo(AGORA.plus(esperado[i]));
        }
        n.falhar("503", false, AGORA);
        assertThat(n.status()).isEqualTo(StatusNotificacao.FALHOU);
        assertThat(n.proximaTentativa()).isNull();
        assertThat(n.ultimoErro()).isEqualTo("503");
    }

    @Test
    void falhaDefinitivaNaoRetenta() {
        var n = whatsapp();
        n.falhar("400 número inexistente", true, AGORA);
        assertThat(n.status()).isEqualTo(StatusNotificacao.FALHOU);
        assertThat(n.tentativas()).isEqualTo(1);
    }

    @Test
    void erroLongoETruncado() {
        var n = whatsapp();
        n.falhar("x".repeat(500), false, AGORA);
        assertThat(n.ultimoErro()).hasSize(300);
    }

    @Test
    void enviadaEReenviar() {
        var n = whatsapp();
        n.enviada(AGORA);
        assertThat(n.status()).isEqualTo(StatusNotificacao.ENVIADA);
        assertThat(n.enviadaEm()).isEqualTo(AGORA);
        assertThatThrownBy(() -> n.reenviar(AGORA)).isInstanceOf(RegraVioladaException.class)
                .extracting("codigo").isEqualTo("NOTIFICACAO_NAO_FALHOU");

        var falhou = whatsapp();
        falhou.falhar("400", true, AGORA);
        falhou.reenviar(AGORA.plusSeconds(60));
        assertThat(falhou.status()).isEqualTo(StatusNotificacao.PENDENTE);
        assertThat(falhou.tentativas()).isZero();
        assertThat(falhou.proximaTentativa()).isEqualTo(AGORA.plusSeconds(60));
    }
}
