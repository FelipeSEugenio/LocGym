package com.locgym.notificacao.dominio;

import com.locgym.compartilhado.erros.RegraVioladaException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Aviso a um aluno, nascido de um evento (no máximo um por evento e canal). IN_APP nasce ENVIADA; WHATSAPP nasce
 * PENDENTE (ou DESCARTADA sem telefone válido) e é enviada pelo agendador, com retentativa ({@link Backoff}).
 */
public class Notificacao {

    static final int MAXIMO_ERRO = 300;

    private final UUID id;
    private final UUID alunoId;
    private final UUID eventoId;
    private final TipoNotificacao tipo;
    private final Canal canal;
    private final String destino;
    private final String mensagem;
    private StatusNotificacao status;
    private int tentativas;
    private Instant proximaTentativa;
    private String ultimoErro;
    private Instant lidaEm;
    private final Instant criadaEm;
    private Instant enviadaEm;

    public Notificacao(UUID id, UUID alunoId, UUID eventoId, TipoNotificacao tipo, Canal canal, String destino,
                       String mensagem, StatusNotificacao status, int tentativas, Instant proximaTentativa,
                       String ultimoErro, Instant lidaEm, Instant criadaEm, Instant enviadaEm) {
        this.id = id;
        this.alunoId = alunoId;
        this.eventoId = eventoId;
        this.tipo = tipo;
        this.canal = canal;
        this.destino = destino;
        this.mensagem = mensagem;
        this.status = status;
        this.tentativas = tentativas;
        this.proximaTentativa = proximaTentativa;
        this.ultimoErro = ultimoErro;
        this.lidaEm = lidaEm;
        this.criadaEm = criadaEm;
        this.enviadaEm = enviadaEm;
    }

    public static Notificacao inApp(UUID alunoId, UUID eventoId, TipoNotificacao tipo, String mensagem, Instant agora) {
        return new Notificacao(UUID.randomUUID(), alunoId, eventoId, tipo, Canal.IN_APP, null, mensagem,
                StatusNotificacao.ENVIADA, 0, null, null, null, agora, agora);
    }

    /** Sem telefone válido, nasce DESCARTADA (com o motivo) e nunca é enviada. */
    public static Notificacao whatsapp(UUID alunoId, UUID eventoId, TipoNotificacao tipo, String mensagem,
                                       Optional<String> destinoE164, Instant agora) {
        if (destinoE164.isEmpty()) {
            return new Notificacao(UUID.randomUUID(), alunoId, eventoId, tipo, Canal.WHATSAPP, null, mensagem,
                    StatusNotificacao.DESCARTADA, 0, null, "Telefone inválido para WhatsApp", null, agora, null);
        }
        return new Notificacao(UUID.randomUUID(), alunoId, eventoId, tipo, Canal.WHATSAPP, destinoE164.get(), mensagem,
                StatusNotificacao.PENDENTE, 0, agora, null, null, agora, null);
    }

    public void enviada(Instant agora) {
        status = StatusNotificacao.ENVIADA;
        enviadaEm = agora;
        proximaTentativa = null;
        ultimoErro = null;
    }

    /** {@code definitivo}: erro que não melhora tentando de novo (ex.: número inexistente). */
    public void falhar(String erro, boolean definitivo, Instant agora) {
        tentativas++;
        ultimoErro = erro == null ? null : erro.substring(0, Math.min(erro.length(), MAXIMO_ERRO));
        if (definitivo || tentativas >= Backoff.MAXIMO_TENTATIVAS) {
            status = StatusNotificacao.FALHOU;
            proximaTentativa = null;
        } else {
            proximaTentativa = agora.plus(Backoff.apos(tentativas));
        }
    }

    public void reenviar(Instant agora) {
        if (status != StatusNotificacao.FALHOU) {
            throw new RegraVioladaException("NOTIFICACAO_NAO_FALHOU", "Só é possível reenviar uma notificação que falhou");
        }
        status = StatusNotificacao.PENDENTE;
        tentativas = 0;
        proximaTentativa = agora;
    }

    public void marcarLida(Instant agora) {
        if (lidaEm == null) {
            lidaEm = agora;
        }
    }

    public UUID id() { return id; }
    public UUID alunoId() { return alunoId; }
    public UUID eventoId() { return eventoId; }
    public TipoNotificacao tipo() { return tipo; }
    public Canal canal() { return canal; }
    public String destino() { return destino; }
    public String mensagem() { return mensagem; }
    public StatusNotificacao status() { return status; }
    public int tentativas() { return tentativas; }
    public Instant proximaTentativa() { return proximaTentativa; }
    public String ultimoErro() { return ultimoErro; }
    public Instant lidaEm() { return lidaEm; }
    public Instant criadaEm() { return criadaEm; }
    public Instant enviadaEm() { return enviadaEm; }
}
