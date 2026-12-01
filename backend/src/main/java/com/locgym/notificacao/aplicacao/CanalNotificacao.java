package com.locgym.notificacao.aplicacao;

/** Porta de envio de avisos externos (WhatsApp Cloud API ou log, conforme a configuração). */
public interface CanalNotificacao {

    /**
     * @param destino telefone E.164 (ex.: +5511987654321)
     * @throws FalhaDeEnvio se o provedor recusar ou estiver indisponível
     */
    void enviar(String destino, String texto);
}
