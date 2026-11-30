package com.locgym.relatorio.aplicacao;

import com.locgym.compartilhado.erros.RequisicaoInvalidaException;
import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.compartilhado.tempo.Calendario;
import com.locgym.relatorio.aplicacao.ConsultaRelatorios.Contagem;
import com.locgym.relatorio.aplicacao.ConsultaRelatorios.FrequenciaDoAluno;
import com.locgym.relatorio.aplicacao.ConsultaRelatorios.FrequenciaNoDia;
import com.locgym.relatorio.aplicacao.ConsultaRelatorios.PorForma;
import com.locgym.relatorio.aplicacao.ConsultaRelatorios.ValorNoDia;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Indicadores do dashboard e relatórios por período (spec da Fase 5, §6). Tudo na academia do contexto. */
@Service
public class ServicoRelatorios {

    /** Dias da série do dashboard e do período padrão da frequência. */
    static final int DIAS_PADRAO = 30;

    static final List<String> STATUS_MATRICULA = List.of("PENDENTE", "ATIVA", "VENCIDA", "SUSPENSA", "CANCELADA");

    public enum Agrupamento { DIA, ALUNO, HORARIO, PROFESSOR }

    public record ContagemAlunos(long ativos, long inativos, long cancelados) {}

    public record SituacaoCobrancas(Contagem pendentes, Contagem atrasadas) {}

    public record PontoSerie(LocalDate data, long total) {}

    public record Indicadores(ContagemAlunos alunos, Map<String, Long> matriculas, long inadimplentes,
                              SituacaoCobrancas cobrancas, Contagem recebidosNoMes, long checkinsHoje,
                              List<PontoSerie> frequencia30Dias) {}

    public record Recebidos(long qtd, BigDecimal valor, List<PorForma> porForma, List<ValorNoDia> porDia) {}

    public record Financeiro(LocalDate de, LocalDate ate, Recebidos recebidos, Contagem pendentes, Contagem atrasadas) {}

    /** {@code pontualidadePct} nulo quando não há check-in com aula. */
    public record Resumo(long total, long livres, Double pontualidadePct) {}

    /** Linha livre: {@code horarioId}, dia, início, fim, aulas, média e pontualidade nulos. */
    public record LinhaHorario(UUID horarioId, Integer diaSemana, LocalTime inicio, LocalTime fim, String tipo,
                               Long aulas, long presencas, Double mediaPorAula, Double pontualidadePct) {}

    public record LinhaProfessor(UUID professorId, String nome, long aulas, long presencas, Double mediaPorAula,
                                 Double pontualidadePct) {}

    /** {@code linhas} conforme o agrupamento; paginação real só em ALUNO. */
    public record Frequencia(LocalDate de, LocalDate ate, String agrupar, Resumo resumo, List<?> linhas,
                             int pagina, int tamanho, long total) {}

    static final String ROTULO_LIVRE = "Sem aula (livre)";

    private final ConsultaRelatorios consulta;
    private final Calendario calendario;

    public ServicoRelatorios(ConsultaRelatorios consulta, Calendario calendario) {
        this.consulta = consulta;
        this.calendario = calendario;
    }

    @Transactional(readOnly = true)
    public Indicadores indicadores() {
        LocalDate hoje = calendario.hoje();
        Map<String, Long> alunos = consulta.alunosPorStatus();
        Map<String, Long> doBanco = consulta.matriculasPorStatus();
        Map<String, Long> matriculas = new LinkedHashMap<>();
        STATUS_MATRICULA.forEach(s -> matriculas.put(s, doBanco.getOrDefault(s, 0L)));
        List<FrequenciaNoDia> serie = consulta.frequenciaPorDia(new Periodo(hoje.minusDays(DIAS_PADRAO - 1), hoje));
        return new Indicadores(
                new ContagemAlunos(alunos.getOrDefault("ATIVO", 0L), alunos.getOrDefault("INATIVO", 0L),
                        alunos.getOrDefault("CANCELADO", 0L)),
                matriculas, consulta.inadimplentes(),
                new SituacaoCobrancas(consulta.cobrancas("PENDENTE"), consulta.cobrancas("ATRASADO")),
                consulta.recebidos(new Periodo(hoje.withDayOfMonth(1), hoje)),
                serie.getLast().total(),
                serie.stream().map(d -> new PontoSerie(d.data(), d.total())).toList());
    }

    /** Período padrão: do dia 1 do mês corrente até hoje. Pendentes e atrasadas são a situação atual. */
    @Transactional(readOnly = true)
    public Financeiro financeiro(LocalDate de, LocalDate ate) {
        LocalDate hoje = calendario.hoje();
        Periodo p = Periodo.de(de, ate, hoje.withDayOfMonth(1), hoje);
        Contagem rec = consulta.recebidos(p);
        return new Financeiro(p.de(), p.ate(),
                new Recebidos(rec.qtd(), rec.valor(), consulta.recebidosPorForma(p), consulta.recebidosPorDia(p)),
                consulta.cobrancas("PENDENTE"), consulta.cobrancas("ATRASADO"));
    }

    /** Período padrão: últimos 30 dias. {@code agrupar} inválido → 400 AGRUPAMENTO_INVALIDO. */
    @Transactional(readOnly = true)
    public Frequencia frequencia(String agrupar, LocalDate de, LocalDate ate, int pagina, int tamanho) {
        Agrupamento modo = agrupamento(agrupar);
        LocalDate hoje = calendario.hoje();
        Periodo p = Periodo.de(de, ate, hoje.minusDays(DIAS_PADRAO - 1), hoje);
        var r = consulta.resumoFrequencia(p);
        var resumo = new Resumo(r.total(), r.livres(), pct(r.pontuais(), r.comAula()));
        return switch (modo) {
            case DIA -> inteira(p, modo, resumo, consulta.frequenciaPorDia(p));
            case ALUNO -> {
                Pagina<FrequenciaDoAluno> pag = consulta.frequenciaPorAluno(p, pagina, tamanho);
                yield new Frequencia(p.de(), p.ate(), nome(modo), resumo, pag.itens(), pag.pagina(), pag.tamanho(),
                        pag.total());
            }
            case HORARIO -> inteira(p, modo, resumo, consulta.frequenciaPorHorario(p).stream()
                    .map(h -> h.horarioId() == null
                            ? new LinhaHorario(null, null, null, null, ROTULO_LIVRE, null, h.presencas(), null, null)
                            : new LinhaHorario(h.horarioId(), h.diaSemana(), h.inicio(), h.fim(), h.tipo(), h.aulas(),
                                    h.presencas(), media(h.presencas(), h.aulas()), pct(h.pontuais(), h.presencas())))
                    .toList());
            case PROFESSOR -> inteira(p, modo, resumo, consulta.frequenciaPorProfessor(p).stream()
                    .map(x -> new LinhaProfessor(x.professorId(), x.nome(), x.aulas(), x.presencas(),
                            media(x.presencas(), x.aulas()), pct(x.pontuais(), x.presencas())))
                    .toList());
        };
    }

    private static Frequencia inteira(Periodo p, Agrupamento modo, Resumo resumo, List<?> linhas) {
        return new Frequencia(p.de(), p.ate(), nome(modo), resumo, linhas, 0, linhas.size(), linhas.size());
    }

    private static String nome(Agrupamento modo) {
        return modo.name().toLowerCase(Locale.ROOT);
    }

    static Agrupamento agrupamento(String valor) {
        String v = valor == null || valor.isBlank() ? "DIA" : valor.strip().toUpperCase(Locale.ROOT);
        try {
            return Agrupamento.valueOf(v);
        } catch (IllegalArgumentException e) {
            throw new RequisicaoInvalidaException("AGRUPAMENTO_INVALIDO",
                    "Agrupamento inválido: use dia, aluno, horario ou professor");
        }
    }

    /** Percentual com uma casa decimal; nulo se não há base. */
    static Double pct(long parte, long todo) {
        return todo == 0 ? null : Math.round(parte * 1000.0 / todo) / 10.0;
    }

    static Double media(long presencas, long aulas) {
        return aulas == 0 ? null : Math.round(presencas * 10.0 / aulas) / 10.0;
    }
}
