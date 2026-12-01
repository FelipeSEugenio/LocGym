package com.locgym.notificacao.dominio;

import com.locgym.compartilhado.paginacao.Pagina;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Avisos da academia do contexto (o isolamento é do RLS). */
public interface NotificacaoRepositorio {

    record Filtro(StatusNotificacao status, TipoNotificacao tipo, UUID alunoId, Canal canal) {}

    /** @return {@code false} se já existe aviso deste evento neste canal (reentrega do Kafka) */
    boolean inserirSeAusente(Notificacao notificacao);

    Optional<Notificacao> porId(UUID id);

    void salvar(Notificacao notificacao);

    /** PENDENTES com próxima tentativa vencida, mais antigas primeiro, travadas até o fim da transação. */
    List<Notificacao> pendentesParaEnvio(Instant agora, int limite);

    /** Mais recentes primeiro. */
    Pagina<Notificacao> listar(Filtro filtro, int pagina, int tamanho);

    long naoLidas(UUID alunoId);

    int marcarLidas(UUID alunoId, Instant agora);
}
