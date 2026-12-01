package com.locgym.notificacao.dominio;

import java.time.Duration;

/** Espera antes da próxima tentativa de envio, pela quantidade de falhas já ocorridas. */
public final class Backoff {

    public static final int MAXIMO_TENTATIVAS = 5;

    private static final Duration[] ESPERAS = {
        Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2)};

    private Backoff() {}

    /** @param tentativas falhas já ocorridas (≥ 1) */
    public static Duration apos(int tentativas) {
        return ESPERAS[Math.min(Math.max(tentativas, 1), ESPERAS.length) - 1];
    }
}
