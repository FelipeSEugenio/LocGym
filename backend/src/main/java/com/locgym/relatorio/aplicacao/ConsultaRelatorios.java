package com.locgym.relatorio.aplicacao;

import com.locgym.compartilhado.paginacao.Pagina;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Porta de leitura dos relatórios; implementada por SQL na infraestrutura, sempre sob o RLS do contexto. */
public interface ConsultaRelatorios {

    record Contagem(long qtd, BigDecimal valor) {}

    record PorForma(String forma, long qtd, BigDecimal valor) {}

    record ValorNoDia(LocalDate data, BigDecimal valor) {}

    record FrequenciaNoDia(LocalDate data, long total, long livres) {}

    record ResumoFrequencia(long total, long livres, long comAula, long pontuais) {}

    record FrequenciaDoAluno(UUID alunoId, String nome, long total, long comAula, long pontuais,
                             LocalDate ultimoCheckin) {}

    /** {@code horarioId} nulo = check-ins livres (sem aula); dia, início, fim e tipo da aula mais recente. */
    record FrequenciaDoHorario(UUID horarioId, Integer diaSemana, LocalTime inicio, LocalTime fim, String tipo,
                               long aulas, long presencas, long pontuais) {}

    record FrequenciaDoProfessor(UUID professorId, String nome, long aulas, long presencas, long pontuais) {}

    /** {@code ultimoCheckin} nulo = nunca treinou; {@code diasSemTreinar} conta desde o início da matrícula. */
    record AlunoEmRisco(UUID alunoId, String nome, String telefone, String plano, LocalDate ultimoCheckin,
                        long diasSemTreinar) {}

    /** {@code mes} no formato AAAA-MM. */
    record ResumoDoMes(String mes, Contagem recebidos, long checkins, long novasMatriculas, long cancelamentos) {}

    record Recebimento(LocalDate data, String aluno, BigDecimal valor, String forma) {}

    /** Contagem por status (nome do enum); status sem registros ficam de fora. */
    Map<String, Long> alunosPorStatus();

    Map<String, Long> matriculasPorStatus();

    /** Alunos distintos com ao menos uma cobrança ATRASADO. */
    long inadimplentes();

    /** Situação atual das cobranças com o status informado (PENDENTE, ATRASADO). */
    Contagem cobrancas(String status);

    /** Cobranças PAGO com data de pagamento no período. */
    Contagem recebidos(Periodo periodo);

    List<PorForma> recebidosPorForma(Periodo periodo);

    /** Um item por dia do período (0 nos dias sem recebimento). */
    List<ValorNoDia> recebidosPorDia(Periodo periodo);

    /** Um item por dia do período (0 nos dias sem check-in); só check-ins ATIVOS. */
    List<FrequenciaNoDia> frequenciaPorDia(Periodo periodo);

    ResumoFrequencia resumoFrequencia(Periodo periodo);

    /** Total desc, nome asc. */
    Pagina<FrequenciaDoAluno> frequenciaPorAluno(Periodo periodo, int pagina, int tamanho);

    /** Horários por dia da semana e início; a linha dos livres (se houver) por último. */
    List<FrequenciaDoHorario> frequenciaPorHorario(Periodo periodo);

    /** Professor da aula (não o atual do horário), por nome. */
    List<FrequenciaDoProfessor> frequenciaPorProfessor(Periodo periodo);

    /** Alunos ATIVOS com matrícula ATIVA sem check-in ATIVO desde {@code limite} (inclusive); mais tempo primeiro. */
    List<AlunoEmRisco> evasao(LocalDate hoje, LocalDate limite);

    /** Um item por mês, de {@code primeiroMes} a {@code ultimoMes} (primeiros dias), zerados quando vazios. */
    List<ResumoDoMes> mensal(LocalDate primeiroMes, LocalDate ultimoMes);

    /** Cobranças pagas no período, por data e nome. */
    List<Recebimento> recebimentos(Periodo periodo);
}
