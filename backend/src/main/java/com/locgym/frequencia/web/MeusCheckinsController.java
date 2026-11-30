package com.locgym.frequencia.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.frequencia.aplicacao.ServicoHistorico;
import com.locgym.frequencia.aplicacao.ServicoHistorico.ItemHistorico;
import com.locgym.frequencia.dominio.Origem;
import com.locgym.frequencia.dominio.Pontualidade;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Portal do aluno (perfil ALUNO): histórico de frequência (só ATIVOS); livre = campos da aula nulos. */
@RestController
class MeusCheckinsController {

    record Item(LocalDate data, @JsonFormat(pattern = "HH:mm") LocalTime hora, String tipo,
                @JsonFormat(pattern = "HH:mm") LocalTime aulaInicio, String professorNome, Origem origem,
                Pontualidade pontualidade) {
        static Item de(ItemHistorico i) {
            var c = i.checkin();
            var a = i.aula();
            return new Item(c.data(), c.hora(), a == null ? null : a.tipo(), a == null ? null : a.inicio(),
                    a == null ? null : a.professorNome(), c.origem(), c.pontualidade());
        }
    }

    record Resumo(long total, long comAula, long pontuais) {}

    record Resposta(List<Item> itens, int pagina, int tamanho, long total, Resumo resumo) {}

    private final ServicoHistorico servico;

    MeusCheckinsController(ServicoHistorico servico) {
        this.servico = servico;
    }

    @GetMapping("/api/v1/eu/checkins")
    Resposta meus(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                  @RequestParam(required = false) Integer pagina, @RequestParam(required = false) Integer tamanho) {
        var r = servico.doUsuarioAtual(de, ate, Pagina.paginaValida(pagina), Pagina.tamanhoValido(tamanho));
        var p = r.pagina();
        var s = r.resumo();
        return new Resposta(p.itens().stream().map(Item::de).toList(), p.pagina(), p.tamanho(), p.total(),
                new Resumo(s.total(), s.comAula(), s.pontuais()));
    }
}
