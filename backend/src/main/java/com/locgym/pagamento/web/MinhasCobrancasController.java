package com.locgym.pagamento.web;

import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.pagamento.aplicacao.ServicoMinhasCobrancas;
import com.locgym.pagamento.aplicacao.ServicoMinhasCobrancas.Situacao;
import com.locgym.pagamento.dominio.Cobranca;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Portal do aluno (perfil ALUNO): situação financeira e cobranças. */
@RestController
class MinhasCobrancasController {

    /** A cobrança em aberto de menor vencimento (a que o PIX do portal quita). */
    record Proxima(UUID id, LocalDate vencimento, BigDecimal valor) {}

    record SituacaoResposta(String tipo, LocalDate vencimentoMaisAntigo, Integer diasDeAtraso, Proxima proxima) {
        static SituacaoResposta de(Situacao s) {
            return new SituacaoResposta(s.tipo().name(), s.vencimentoMaisAntigo(), s.diasDeAtraso(),
                    s.proxima() == null ? null : new Proxima(s.proxima().id(), s.proxima().vencimento(), s.proxima().valor()));
        }
    }

    record Item(UUID id, LocalDate vencimento, LocalDate periodoInicio, LocalDate periodoFim, BigDecimal valor,
                String status, LocalDate dataPagamento, String forma) {
        static Item de(Cobranca c) {
            return new Item(c.id(), c.vencimento(), c.periodoInicio(), c.periodoFim(), c.valor(), c.status().name(),
                    c.dataPagamento(), c.forma() == null ? null : c.forma().name());
        }
    }

    record Resposta(SituacaoResposta situacao, List<Item> itens, int pagina, int tamanho, long total) {}

    private final ServicoMinhasCobrancas servico;

    MinhasCobrancasController(ServicoMinhasCobrancas servico) {
        this.servico = servico;
    }

    @GetMapping("/api/v1/eu/cobrancas")
    Resposta minhas(@RequestParam(required = false) Integer pagina,
                     @RequestParam(required = false) Integer tamanho) {
        var r = servico.doUsuarioAtual(Pagina.paginaValida(pagina), Pagina.tamanhoValido(tamanho));
        var p = r.cobrancas();
        return new Resposta(SituacaoResposta.de(r.situacao()), p.itens().stream().map(Item::de).toList(),
                p.pagina(), p.tamanho(), p.total());
    }
}
