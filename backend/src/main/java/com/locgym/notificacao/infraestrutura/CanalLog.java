package com.locgym.notificacao.infraestrutura;

import com.locgym.notificacao.aplicacao.CanalNotificacao;
import com.locgym.notificacao.dominio.Telefone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Canal externo sem credenciais: registra o aviso no log (telefone mascarado) e o considera entregue. */
class CanalLog implements CanalNotificacao {

    private static final Logger log = LoggerFactory.getLogger(CanalLog.class);

    @Override
    public void enviar(String destino, String texto) {
        log.info("WhatsApp (simulado, sem credenciais) para {}: {}", Telefone.mascarar(destino), texto);
    }
}
