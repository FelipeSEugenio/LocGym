package com.locgym.notificacao.web;

import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.notificacao.aplicacao.ServicoNotificacoes;
import com.locgym.notificacao.dominio.Canal;
import com.locgym.notificacao.dominio.Notificacao;
import com.locgym.notificacao.dominio.StatusNotificacao;
import com.locgym.notificacao.dominio.Telefone;
import com.locgym.notificacao.dominio.TipoNotificacao;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Painel admin: avisos da academia (todos os canais) e reenvio dos que falharam. */
@RestController
@RequestMapping("/api/v1/notificacoes")
class NotificacoesController {

    /** {@code destino} mascarado: a tela não precisa do telefone inteiro. */
    record NotificacaoResposta(UUID id, UUID alunoId, String alunoNome, TipoNotificacao tipo, Canal canal,
                               String destino, String mensagem, StatusNotificacao status, int tentativas,
                               String ultimoErro, Instant criadaEm, Instant enviadaEm, Instant proximaTentativa) {
        static NotificacaoResposta de(Notificacao n, Map<UUID, String> nomes) {
            return new NotificacaoResposta(n.id(), n.alunoId(), nomes.get(n.alunoId()), n.tipo(), n.canal(),
                    Telefone.mascarar(n.destino()), n.mensagem(), n.status(), n.tentativas(), n.ultimoErro(),
                    n.criadaEm(), n.enviadaEm(), n.proximaTentativa());
        }
    }

    private final ServicoNotificacoes servico;

    NotificacoesController(ServicoNotificacoes servico) {
        this.servico = servico;
    }

    @GetMapping
    Pagina<NotificacaoResposta> listar(@RequestParam(required = false) StatusNotificacao status,
                                       @RequestParam(required = false) TipoNotificacao tipo,
                                       @RequestParam(required = false) Canal canal,
                                       @RequestParam(required = false) Integer pagina,
                                       @RequestParam(required = false) Integer tamanho) {
        Pagina<Notificacao> p = servico.listar(status, tipo, canal, Pagina.paginaValida(pagina),
                Pagina.tamanhoValido(tamanho));
        var nomes = servico.nomesDosAlunos(p.itens().stream().map(Notificacao::alunoId).distinct().toList());
        return p.mapear(n -> NotificacaoResposta.de(n, nomes));
    }

    @PostMapping("/{id}/reenviar")
    NotificacaoResposta reenviar(@PathVariable UUID id) {
        Notificacao n = servico.reenviar(id);
        return NotificacaoResposta.de(n, servico.nomesDosAlunos(java.util.List.of(n.alunoId())));
    }
}
