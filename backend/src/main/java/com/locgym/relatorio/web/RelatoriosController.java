package com.locgym.relatorio.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.relatorio.aplicacao.ServicoRelatorios;
import com.locgym.relatorio.aplicacao.ServicoRelatorios.Financeiro;
import com.locgym.relatorio.aplicacao.ServicoRelatorios.Frequencia;
import com.locgym.relatorio.aplicacao.ServicoRelatorios.Indicadores;
import com.locgym.relatorio.aplicacao.ServicoRelatorios.LinhaHorario;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard e relatórios (perfil ADMIN, academia do contexto). */
@RestController
@RequestMapping("/api/v1/relatorios")
class RelatoriosController {

    /** Horas como "HH:mm", como no resto da API. */
    record LinhaHorarioResposta(UUID horarioId, Integer diaSemana, @JsonFormat(pattern = "HH:mm") LocalTime inicio,
                                @JsonFormat(pattern = "HH:mm") LocalTime fim, String tipo, Long aulas, long presencas,
                                Double mediaPorAula, Double pontualidadePct) {
        static LinhaHorarioResposta de(LinhaHorario l) {
            return new LinhaHorarioResposta(l.horarioId(), l.diaSemana(), l.inicio(), l.fim(), l.tipo(), l.aulas(),
                    l.presencas(), l.mediaPorAula(), l.pontualidadePct());
        }
    }

    private final ServicoRelatorios servico;

    RelatoriosController(ServicoRelatorios servico) {
        this.servico = servico;
    }

    @GetMapping("/indicadores")
    Indicadores indicadores() {
        return servico.indicadores();
    }

    @GetMapping("/financeiro")
    Financeiro financeiro(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate de,
                          @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate ate) {
        return servico.financeiro(de, ate);
    }

    @GetMapping("/frequencia")
    Frequencia frequencia(@RequestParam(required = false) String agrupar,
                          @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate de,
                          @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate ate,
                          @RequestParam(required = false) Integer pagina,
                          @RequestParam(required = false) Integer tamanho) {
        Frequencia f = servico.frequencia(agrupar, de, ate, Pagina.paginaValida(pagina), Pagina.tamanhoValido(tamanho));
        if (!f.linhas().isEmpty() && f.linhas().getFirst() instanceof LinhaHorario) {
            return new Frequencia(f.de(), f.ate(), f.agrupar(), f.resumo(),
                    f.linhas().stream().map(l -> LinhaHorarioResposta.de((LinhaHorario) l)).toList(),
                    f.pagina(), f.tamanho(), f.total());
        }
        return f;
    }

    @GetMapping("/evasao")
    java.util.List<com.locgym.relatorio.aplicacao.ConsultaRelatorios.AlunoEmRisco> evasao(
            @RequestParam(required = false) Integer dias) {
        return servico.evasao(dias);
    }

    @GetMapping("/mensal")
    java.util.List<com.locgym.relatorio.aplicacao.ConsultaRelatorios.ResumoDoMes> mensal() {
        return servico.mensal();
    }

    @GetMapping("/frequencia.csv")
    org.springframework.http.ResponseEntity<byte[]> frequenciaCsv(
            @RequestParam(required = false) String agrupar,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate ate) {
        return arquivo(servico.csvFrequencia(agrupar, de, ate));
    }

    @GetMapping("/recebimentos.csv")
    org.springframework.http.ResponseEntity<byte[]> recebimentosCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate ate) {
        return arquivo(servico.csvRecebimentos(de, ate));
    }

    private static org.springframework.http.ResponseEntity<byte[]> arquivo(ServicoRelatorios.ArquivoCsv csv) {
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment().filename(csv.nome()).build().toString())
                .body(csv.conteudo().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
