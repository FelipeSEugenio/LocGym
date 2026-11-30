package com.locgym.notificacao.aplicacao;

import com.locgym.academia.Academias;
import com.locgym.aluno.Alunos;
import com.locgym.compartilhado.auditoria.AcaoAuditada;
import com.locgym.compartilhado.auditoria.Auditoria;
import com.locgym.compartilhado.erros.NaoEncontradoException;
import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.compartilhado.tenancy.TenantContext;
import com.locgym.notificacao.dominio.Canal;
import com.locgym.notificacao.dominio.Mensagens;
import com.locgym.notificacao.dominio.StatusNotificacao;
import com.locgym.notificacao.dominio.Notificacao;
import com.locgym.notificacao.dominio.NotificacaoRepositorio;
import com.locgym.notificacao.dominio.Telefone;
import com.locgym.notificacao.dominio.TipoNotificacao;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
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
    private final Auditoria auditoria;
    private final Clock clock;

    /** Página de avisos do aluno e quantos ainda não foram lidos. */
    public record MeusAvisos(Pagina<Notificacao> avisos, long naoLidos) {}

    public ServicoNotificacoes(NotificacaoRepositorio notificacoes, Alunos alunos, Academias academias,
                               Auditoria auditoria, Clock clock) {
        this.notificacoes = notificacoes;
        this.alunos = alunos;
        this.academias = academias;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Painel admin: avisos da academia, mais recentes primeiro. */
    @Transactional(readOnly = true)
    public Pagina<Notificacao> listar(StatusNotificacao status, TipoNotificacao tipo, Canal canal, int pagina,
                                      int tamanho) {
        return notificacoes.listar(new NotificacaoRepositorio.Filtro(status, tipo, null, canal), pagina, tamanho);
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> nomesDosAlunos(Collection<UUID> ids) {
        return alunos.nomes(ids);
    }

    /** Só de FALHOU: volta a PENDENTE para agora, com as tentativas zeradas. Auditado. */
    @Transactional
    public Notificacao reenviar(UUID id) {
        Notificacao n = notificacoes.porId(id).orElseThrow(() -> new NaoEncontradoException("Notificação não encontrada"));
        int tentativas = n.tentativas();
        n.reenviar(clock.instant());
        notificacoes.salvar(n);
        auditoria.registrar(AcaoAuditada.NOTIFICACAO_REENVIADA, "notificacao", id,
                Map.of("status", "FALHOU", "tentativas", tentativas), Map.of("status", "PENDENTE"));
        return n;
    }

    /** Portal do aluno: avisos IN_APP do próprio aluno. */
    @Transactional(readOnly = true)
    public MeusAvisos meusAvisos(int pagina, int tamanho) {
        UUID alunoId = alunoDoUsuario();
        return new MeusAvisos(notificacoes.listar(new NotificacaoRepositorio.Filtro(null, null, alunoId, Canal.IN_APP),
                pagina, tamanho), notificacoes.naoLidas(alunoId));
    }

    /** @return quantos avisos foram marcados como lidos agora */
    @Transactional
    public int marcarLidos() {
        return notificacoes.marcarLidas(alunoDoUsuario(), clock.instant());
    }

    private UUID alunoDoUsuario() {
        return alunos.idDoUsuario(TenantContext.exigir().usuarioId())
                .orElseThrow(() -> new NaoEncontradoException("Aluno não encontrado"));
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
