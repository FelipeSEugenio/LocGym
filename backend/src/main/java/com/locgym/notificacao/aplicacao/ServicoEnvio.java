package com.locgym.notificacao.aplicacao;

import com.locgym.academia.Academias;
import com.locgym.compartilhado.tenancy.ContextoTenant;
import com.locgym.compartilhado.tenancy.TenantContext;
import com.locgym.notificacao.dominio.Notificacao;
import com.locgym.notificacao.dominio.NotificacaoRepositorio;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Envia os avisos externos pendentes, academia por academia (contexto {@code sistema}, sob RLS), cada uma na sua
 * transação; as linhas ficam travadas ({@code skip locked}) enquanto são enviadas. Falha numa academia não impede
 * as outras.
 */
@Service
public class ServicoEnvio {

    static final int LOTE = 50;

    private static final Logger log = LoggerFactory.getLogger(ServicoEnvio.class);

    private final NotificacaoRepositorio notificacoes;
    private final CanalNotificacao canal;
    private final Academias academias;
    private final TransactionTemplate tx;
    private final Clock clock;

    public ServicoEnvio(NotificacaoRepositorio notificacoes, CanalNotificacao canal, Academias academias,
                        TransactionTemplate tx, Clock clock) {
        this.notificacoes = notificacoes;
        this.canal = canal;
        this.academias = academias;
        this.tx = tx;
        this.clock = clock;
    }

    /** @return quantos avisos foram entregues */
    public int enviarPendentes() {
        Optional<ContextoTenant> anterior = TenantContext.atual();
        int enviadas = 0;
        try {
            for (UUID academiaId : academias.ativas()) {
                TenantContext.definir(ContextoTenant.sistema(academiaId));
                try {
                    Integer n = tx.execute(s -> enviarDaAcademia());
                    enviadas += n == null ? 0 : n;
                } catch (RuntimeException e) {
                    log.error("Envio de avisos falhou para a academia {}", academiaId, e);
                } finally {
                    TenantContext.limpar();
                }
            }
        } finally {
            anterior.ifPresent(TenantContext::definir);
        }
        return enviadas;
    }

    private int enviarDaAcademia() {
        int enviadas = 0;
        for (Notificacao n : notificacoes.pendentesParaEnvio(clock.instant(), LOTE)) {
            try {
                canal.enviar(n.destino(), n.mensagem());
                n.enviada(clock.instant());
                enviadas++;
            } catch (FalhaDeEnvio f) {
                n.falhar(f.getMessage(), f.definitiva(), clock.instant());
            } catch (RuntimeException e) {
                // erro inesperado do adaptador: só esta notificação falha (temporária); as já entregues do lote
                // continuam ENVIADAS — desfazer a transação faria o WhatsApp ser reenviado a cada ciclo
                log.error("Erro inesperado ao enviar a notificação {}", n.id(), e);
                n.falhar("Erro inesperado: " + e.getClass().getSimpleName(), false, clock.instant());
            }
            notificacoes.salvar(n);
        }
        return enviadas;
    }
}
