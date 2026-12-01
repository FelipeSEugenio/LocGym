package com.locgym.relatorio.infraestrutura;

import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.relatorio.aplicacao.ConsultaRelatorios;
import com.locgym.relatorio.aplicacao.Periodo;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Consultas de leitura sobre aluno, matrícula, pagamento, aula, professor e checkin (ADR-024). Não filtram por
 * academia: o RLS do PostgreSQL restringe tudo à academia do contexto da transação.
 */
@Repository
class RelatoriosJdbc implements ConsultaRelatorios {

    /** Check-ins que contam: só ATIVOS, no período. */
    private static final String CHECKINS_DO_PERIODO = " c.status = 'ATIVO' and c.data between :de and :ate ";

    private final NamedParameterJdbcTemplate jdbc;

    RelatoriosJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource params(Periodo p) {
        return new MapSqlParameterSource().addValue("de", p.de()).addValue("ate", p.ate());
    }

    private Map<String, Long> porStatus(String tabela) {
        Map<String, Long> r = new HashMap<>();
        jdbc.query("select status, count(*) as qtd from " + tabela + " group by status",
                rs -> { r.put(rs.getString("status"), rs.getLong("qtd")); });
        return r;
    }

    @Override
    public Map<String, Long> alunosPorStatus() {
        return porStatus("aluno");
    }

    @Override
    public Map<String, Long> matriculasPorStatus() {
        return porStatus("matricula");
    }

    @Override
    public long inadimplentes() {
        Long n = jdbc.queryForObject("select count(distinct aluno_id) from pagamento where status = 'ATRASADO'",
                Map.of(), Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public Contagem cobrancas(String status) {
        return jdbc.queryForObject(
                "select count(*) as qtd, coalesce(sum(valor), 0) as valor from pagamento where status = :status",
                Map.of("status", status), (rs, i) -> new Contagem(rs.getLong("qtd"), rs.getBigDecimal("valor")));
    }

    @Override
    public Contagem recebidos(Periodo p) {
        return jdbc.queryForObject("""
                select count(*) as qtd, coalesce(sum(valor), 0) as valor from pagamento
                 where status = 'PAGO' and data_pagamento between :de and :ate
                """, params(p), (rs, i) -> new Contagem(rs.getLong("qtd"), rs.getBigDecimal("valor")));
    }

    @Override
    public List<PorForma> recebidosPorForma(Periodo p) {
        return jdbc.query("""
                select forma, count(*) as qtd, sum(valor) as valor from pagamento
                 where status = 'PAGO' and data_pagamento between :de and :ate
                 group by forma order by sum(valor) desc, forma
                """, params(p), (rs, i) -> new PorForma(rs.getString("forma"), rs.getLong("qtd"),
                rs.getBigDecimal("valor")));
    }

    @Override
    public List<ValorNoDia> recebidosPorDia(Periodo p) {
        return jdbc.query("""
                select d.dia, coalesce(sum(pg.valor), 0) as valor
                  from (select cast(g as date) as dia
                          from generate_series(cast(:de as date), cast(:ate as date), interval '1 day') g) d
                  left join pagamento pg on pg.data_pagamento = d.dia and pg.status = 'PAGO'
                 group by d.dia order by d.dia
                """, params(p), (rs, i) -> new ValorNoDia(rs.getObject("dia", LocalDate.class),
                rs.getBigDecimal("valor")));
    }

    @Override
    public List<FrequenciaNoDia> frequenciaPorDia(Periodo p) {
        return jdbc.query("""
                select d.dia, count(c.id) as total, count(c.id) filter (where c.aula_id is null) as livres
                  from (select cast(g as date) as dia
                          from generate_series(cast(:de as date), cast(:ate as date), interval '1 day') g) d
                  left join checkin c on c.data = d.dia and c.status = 'ATIVO'
                 group by d.dia order by d.dia
                """, params(p), (rs, i) -> new FrequenciaNoDia(rs.getObject("dia", LocalDate.class),
                rs.getLong("total"), rs.getLong("livres")));
    }

    @Override
    public ResumoFrequencia resumoFrequencia(Periodo p) {
        return jdbc.queryForObject("""
                select count(*) as total, count(*) filter (where c.aula_id is null) as livres,
                       count(c.aula_id) as com_aula, count(*) filter (where c.pontualidade = 'PONTUAL') as pontuais
                  from checkin c where""" + CHECKINS_DO_PERIODO, params(p),
                (rs, i) -> new ResumoFrequencia(rs.getLong("total"), rs.getLong("livres"), rs.getLong("com_aula"),
                        rs.getLong("pontuais")));
    }

    @Override
    public Pagina<FrequenciaDoAluno> frequenciaPorAluno(Periodo p, int pagina, int tamanho) {
        var params = params(p).addValue("limite", tamanho).addValue("deslocamento", (long) pagina * tamanho);
        Long total = jdbc.queryForObject("select count(distinct c.aluno_id) from checkin c where" + CHECKINS_DO_PERIODO,
                params, Long.class);
        List<FrequenciaDoAluno> itens = jdbc.query("""
                select c.aluno_id, a.nome, count(*) as total, count(c.aula_id) as com_aula,
                       count(*) filter (where c.pontualidade = 'PONTUAL') as pontuais, max(c.data) as ultimo
                  from checkin c join aluno a on a.id = c.aluno_id
                 where""" + CHECKINS_DO_PERIODO + """
                 group by c.aluno_id, a.nome
                 order by count(*) desc, lower(a.nome), c.aluno_id
                 limit :limite offset :deslocamento
                """, params, (rs, i) -> new FrequenciaDoAluno(rs.getObject("aluno_id", UUID.class),
                rs.getString("nome"), rs.getLong("total"), rs.getLong("com_aula"), rs.getLong("pontuais"),
                rs.getObject("ultimo", LocalDate.class)));
        return new Pagina<>(itens, pagina, tamanho, total == null ? 0 : total);
    }

    @Override
    public List<FrequenciaDoHorario> frequenciaPorHorario(Periodo p) {
        List<FrequenciaDoHorario> linhas = new java.util.ArrayList<>(jdbc.query("""
                select a.horario_id,
                       cast(extract(isodow from max(a.data)) as int) as dia_semana,
                       (array_agg(a.inicio order by a.data desc))[1] as inicio,
                       (array_agg(a.fim order by a.data desc))[1] as fim,
                       (array_agg(a.tipo order by a.data desc))[1] as tipo,
                       count(distinct a.id) as aulas, count(*) as presencas,
                       count(*) filter (where c.pontualidade = 'PONTUAL') as pontuais
                  from checkin c join aula a on a.id = c.aula_id
                 where""" + CHECKINS_DO_PERIODO + """
                 group by a.horario_id
                 order by dia_semana, inicio, tipo, a.horario_id
                """, params(p), (rs, i) -> new FrequenciaDoHorario(rs.getObject("horario_id", UUID.class),
                rs.getInt("dia_semana"), rs.getObject("inicio", LocalTime.class), rs.getObject("fim", LocalTime.class),
                rs.getString("tipo"), rs.getLong("aulas"), rs.getLong("presencas"), rs.getLong("pontuais"))));
        Long livres = jdbc.queryForObject(
                "select count(*) from checkin c where c.aula_id is null and" + CHECKINS_DO_PERIODO, params(p),
                Long.class);
        if (livres != null && livres > 0) {
            linhas.add(new FrequenciaDoHorario(null, null, null, null, null, 0, livres, 0));
        }
        return linhas;
    }

    @Override
    public List<FrequenciaDoProfessor> frequenciaPorProfessor(Periodo p) {
        return jdbc.query("""
                select a.professor_id, pr.nome, count(distinct a.id) as aulas, count(*) as presencas,
                       count(*) filter (where c.pontualidade = 'PONTUAL') as pontuais
                  from checkin c join aula a on a.id = c.aula_id join professor pr on pr.id = a.professor_id
                 where""" + CHECKINS_DO_PERIODO + """
                 group by a.professor_id, pr.nome
                 order by lower(pr.nome), a.professor_id
                """, params(p), (rs, i) -> new FrequenciaDoProfessor(rs.getObject("professor_id", UUID.class),
                rs.getString("nome"), rs.getLong("aulas"), rs.getLong("presencas"), rs.getLong("pontuais")));
    }

    @Override
    public List<AlunoEmRisco> evasao(LocalDate hoje, LocalDate limite) {
        return jdbc.query("""
                select a.id, a.nome, a.telefone, p.nome as plano, ult.ultimo,
                       coalesce(ult.ultimo, m.data_inicio) as referencia
                  from aluno a
                  join matricula m on m.aluno_id = a.id and m.status = 'ATIVA'
                  join plano p on p.id = m.plano_id
                  left join lateral (select max(c.data) as ultimo from checkin c
                                      where c.aluno_id = a.id and c.status = 'ATIVO') ult on true
                 where a.status = 'ATIVO' and coalesce(ult.ultimo, m.data_inicio) <= :limite
                 order by coalesce(ult.ultimo, m.data_inicio), lower(a.nome), a.id
                """, new MapSqlParameterSource("limite", limite), (rs, i) -> {
                    LocalDate referencia = rs.getObject("referencia", LocalDate.class);
                    return new AlunoEmRisco(rs.getObject("id", UUID.class), rs.getString("nome"),
                            rs.getString("telefone"), rs.getString("plano"), rs.getObject("ultimo", LocalDate.class),
                            java.time.temporal.ChronoUnit.DAYS.between(referencia, hoje));
                });
    }

    @Override
    public List<ResumoDoMes> mensal(LocalDate primeiroMes, LocalDate ultimoMes) {
        return jdbc.query("""
                with meses as (
                    select cast(g as date) as inicio, cast(g + interval '1 month' as date) as fim
                      from generate_series(cast(:de as date), cast(:ate as date), interval '1 month') g)
                select to_char(m.inicio, 'YYYY-MM') as mes,
                       (select count(*) from pagamento p where p.status = 'PAGO'
                           and p.data_pagamento >= m.inicio and p.data_pagamento < m.fim) as rec_qtd,
                       (select coalesce(sum(p.valor), 0) from pagamento p where p.status = 'PAGO'
                           and p.data_pagamento >= m.inicio and p.data_pagamento < m.fim) as rec_valor,
                       (select count(*) from checkin c where c.status = 'ATIVO'
                           and c.data >= m.inicio and c.data < m.fim) as checkins,
                       (select count(*) from matricula x where x.data_inicio >= m.inicio and x.data_inicio < m.fim)
                           as novas,
                       (select count(*) from auditoria au where au.acao = 'MATRICULA_CANCELADA'
                           and cast(au.ocorrido_em at time zone 'America/Sao_Paulo' as date) >= m.inicio
                           and cast(au.ocorrido_em at time zone 'America/Sao_Paulo' as date) < m.fim) as cancelamentos
                  from meses m
                 order by m.inicio
                """, new MapSqlParameterSource("de", primeiroMes).addValue("ate", ultimoMes),
                (rs, i) -> new ResumoDoMes(rs.getString("mes"),
                        new Contagem(rs.getLong("rec_qtd"), rs.getBigDecimal("rec_valor")), rs.getLong("checkins"),
                        rs.getLong("novas"), rs.getLong("cancelamentos")));
    }

    @Override
    public List<Recebimento> recebimentos(Periodo p) {
        return jdbc.query("""
                select pg.data_pagamento, a.nome, pg.valor, pg.forma
                  from pagamento pg join aluno a on a.id = pg.aluno_id
                 where pg.status = 'PAGO' and pg.data_pagamento between :de and :ate
                 order by pg.data_pagamento, lower(a.nome), pg.id
                """, params(p), (rs, i) -> new Recebimento(rs.getObject("data_pagamento", LocalDate.class),
                rs.getString("nome"), rs.getBigDecimal("valor"), rs.getString("forma")));
    }
}
