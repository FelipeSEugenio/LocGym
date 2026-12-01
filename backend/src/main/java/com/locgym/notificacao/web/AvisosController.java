package com.locgym.notificacao.web;

import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.notificacao.aplicacao.ServicoNotificacoes;
import com.locgym.notificacao.dominio.TipoNotificacao;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Portal do aluno (perfil ALUNO): os próprios avisos, sempre do usuário logado. */
@RestController
class AvisosController {

    record Aviso(UUID id, TipoNotificacao tipo, String mensagem, Instant criadaEm, boolean lida) {}

    record Resposta(List<Aviso> itens, int pagina, int tamanho, long total, long naoLidos) {}

    private final ServicoNotificacoes servico;

    AvisosController(ServicoNotificacoes servico) {
        this.servico = servico;
    }

    @GetMapping("/api/v1/eu/avisos")
    Resposta meus(@RequestParam(required = false) Integer pagina, @RequestParam(required = false) Integer tamanho) {
        var r = servico.meusAvisos(Pagina.paginaValida(pagina), Pagina.tamanhoValido(tamanho));
        var p = r.avisos();
        return new Resposta(p.itens().stream()
                .map(n -> new Aviso(n.id(), n.tipo(), n.mensagem(), n.criadaEm(), n.lidaEm() != null)).toList(),
                p.pagina(), p.tamanho(), p.total(), r.naoLidos());
    }

    @PostMapping("/api/v1/eu/avisos/lidos")
    Map<String, Integer> marcarLidos() {
        return Map.of("marcados", servico.marcarLidos());
    }
}
