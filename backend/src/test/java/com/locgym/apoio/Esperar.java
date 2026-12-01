package com.locgym.apoio;

import java.time.Duration;
import java.util.function.BooleanSupplier;

/** Espera ativa curta para efeitos assíncronos (ex.: consumidor Kafka) nos testes de integração. */
public final class Esperar {

    private Esperar() {}

    public static void ate(BooleanSupplier condicao, Duration limite, String descricao) {
        long fim = System.nanoTime() + limite.toNanos();
        while (System.nanoTime() < fim) {
            if (condicao.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError("Tempo esgotado esperando: " + descricao);
    }
}
