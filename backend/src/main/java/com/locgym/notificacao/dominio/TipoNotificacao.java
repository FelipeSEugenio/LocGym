package com.locgym.notificacao.dominio;

import java.util.Arrays;
import java.util.Optional;

/** Evento de origem de cada aviso e se ele também vai por canal externo (WhatsApp). */
public enum TipoNotificacao {
    COBRANCA_GERADA("pagamento.gerado", true),
    COBRANCA_ATRASADA("pagamento.atrasado", true),
    PAGAMENTO_CONFIRMADO("pagamento.registrado", false),
    MATRICULA_VENCIDA("matricula.vencida", true),
    MATRICULA_RENOVADA("matricula.renovada", false),
    CHECKIN_CONFIRMADO("checkin.registrado", false);

    private final String evento;
    private final boolean externo;

    TipoNotificacao(String evento, boolean externo) {
        this.evento = evento;
        this.externo = externo;
    }

    public String evento() {
        return evento;
    }

    public boolean externo() {
        return externo;
    }

    public static Optional<TipoNotificacao> doEvento(String tipoEvento) {
        return Arrays.stream(values()).filter(t -> t.evento.equals(tipoEvento)).findFirst();
    }
}
