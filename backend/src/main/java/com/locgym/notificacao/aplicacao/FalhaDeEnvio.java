package com.locgym.notificacao.aplicacao;

/** Falha ao entregar um aviso pelo canal externo. {@code definitiva}: tentar de novo não adianta (ex.: 4xx). */
public class FalhaDeEnvio extends RuntimeException {

    private final boolean definitiva;

    public FalhaDeEnvio(String mensagem, boolean definitiva) {
        this(mensagem, definitiva, null);
    }

    public FalhaDeEnvio(String mensagem, boolean definitiva, Throwable causa) {
        super(mensagem, causa);
        this.definitiva = definitiva;
    }

    public boolean definitiva() {
        return definitiva;
    }
}
