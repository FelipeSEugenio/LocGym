package com.locgym.notificacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MensagensTest {

    @Test
    void cobrancaGerada() {
        assertThat(Mensagens.texto(TipoNotificacao.COBRANCA_GERADA, "Ana",
                Map.of("valor", "1800.00", "vencimento", "2026-12-05")))
                .isEqualTo("Olá, Ana! Sua mensalidade de R$ 1.800,00 vence em 05/12.");
    }

    @Test
    void cobrancaAtrasada() {
        assertThat(Mensagens.texto(TipoNotificacao.COBRANCA_ATRASADA, "Diego",
                Map.of("valor", "180", "vencimento", "2026-11-26")))
                .isEqualTo("Olá, Diego! Sua mensalidade de R$ 180,00 venceu em 26/11. "
                        + "Regularize na recepção para continuar treinando.");
    }

    @Test
    void pagamentoConfirmadoMatriculaECheckin() {
        assertThat(Mensagens.texto(TipoNotificacao.PAGAMENTO_CONFIRMADO, "Ana", Map.of("valor", "180.5")))
                .isEqualTo("Olá, Ana! Recebemos seu pagamento de R$ 180,50. Obrigado!");
        assertThat(Mensagens.texto(TipoNotificacao.MATRICULA_VENCIDA, "Ana", Map.of("vigenteAte", "2026-11-10")))
                .isEqualTo("Olá, Ana. Sua matrícula venceu em 10/11 por falta de pagamento. "
                        + "Fale com a recepção para reativar.");
        assertThat(Mensagens.texto(TipoNotificacao.MATRICULA_RENOVADA, "Ana", Map.of("vigenteAte", "2027-01-10")))
                .isEqualTo("Olá, Ana! Sua matrícula foi renovada até 10/01/2027.");
        assertThat(Mensagens.texto(TipoNotificacao.CHECKIN_CONFIRMADO, "Ana",
                Map.of("data", "2026-11-23", "hora", "19:05:00")))
                .isEqualTo("Presença registrada em 23/11 às 19:05. Bom treino, Ana!");
    }

    @Test
    void campoAusenteOuInvalidoEhArgumentoInvalido() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                Mensagens.texto(TipoNotificacao.COBRANCA_GERADA, "Ana", Map.of("valor", "10")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("COBRANCA_GERADA");
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                Mensagens.texto(TipoNotificacao.MATRICULA_VENCIDA, "Ana", Map.of("vigenteAte", "ontem")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tipoDoEvento() {
        assertThat(TipoNotificacao.doEvento("pagamento.gerado")).contains(TipoNotificacao.COBRANCA_GERADA);
        assertThat(TipoNotificacao.doEvento("checkin.excluido")).isEmpty();
        assertThat(TipoNotificacao.COBRANCA_ATRASADA.externo()).isTrue();
        assertThat(TipoNotificacao.CHECKIN_CONFIRMADO.externo()).isFalse();
    }
}
