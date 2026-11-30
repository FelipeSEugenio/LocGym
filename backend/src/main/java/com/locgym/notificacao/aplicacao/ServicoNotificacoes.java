package com.locgym.notificacao.aplicacao;

import com.locgym.academia.Academias;
import com.locgym.aluno.Alunos;
import com.locgym.notificacao.dominio.Mensagens;
import com.locgym.notificacao.dominio.Notificacao;
import com.locgym.notificacao.dominio.NotificacaoRepositorio;
import com.locgym.notificacao.dominio.Telefone;
import com.locgym.notificacao.dominio.TipoNotificacao;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Transforma eventos em avisos, na academia do contexto (o consumidor define o contexto pelo envelope). */
@Service
public class ServicoNotificacoes {

    private static final Logger log = LoggerFactory.getLogger(ServicoNotificacoes.class);

    private final NotificacaoRepositorio notificacoes;
    private final Alunos alunos;
    private final Academias academias;
    private final Clock clock;

    public ServicoNotificacoes(NotificacaoRepositorio notificacoes, Alunos alunos, Academias academias, Clock clock) {
        this.notificacoes = notificacoes;
        this.alunos = alunos;
        this.academias = academias;
        this.clock = clock;
    }

    /**
     * Idempotente: reentregas do mesmo evento não criam avisos novos. Eventos sem aviso, sem aluno ou de aluno que
     * não existe na academia são ignorados. @return quantos avisos novos foram gravados
     */
    @Transactional
    public int registrar(EventoRecebido evento) {
        var tipo = TipoNotificacao.doEvento(evento.tipo());
        String alunoTexto = evento.dados().get("alunoId");
        if (tipo.isEmpty() || alunoTexto == null) {
            return 0;
        }
        UUID alunoId = UUID.fromString(alunoTexto);
        var contato = alunos.contato(alunoId);
        if (contato.isEmpty()) {
            log.warn("Evento {} ({}) de aluno inexistente na academia {}: ignorado", evento.eventoId(), evento.tipo(),
                    evento.academiaId());
            return 0;
        }
        String mensagem = Mensagens.texto(tipo.get(), primeiroNome(contato.get().nome()), evento.dados());
        Instant agora = clock.instant();
        int novas = notificacoes.inserirSeAusente(
                Notificacao.inApp(alunoId, evento.eventoId(), tipo.get(), mensagem, agora)) ? 1 : 0;
        if (tipo.get().externo() && academias.notificacoesWhatsapp(evento.academiaId())) {
            novas += notificacoes.inserirSeAusente(Notificacao.whatsapp(alunoId, evento.eventoId(), tipo.get(), mensagem,
                    Telefone.e164(contato.get().telefone()), agora)) ? 1 : 0;
        }
        return novas;
    }

    static String primeiroNome(String nome) {
        String limpo = nome.strip();
        int espaco = limpo.indexOf(' ');
        return espaco < 0 ? limpo : limpo.substring(0, espaco);
    }
}
