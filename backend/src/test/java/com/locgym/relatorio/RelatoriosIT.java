package com.locgym.relatorio;

import static com.locgym.apoio.Cenarios.comoAdmin;
import static com.locgym.apoio.Cenarios.comoAluno;
import static com.locgym.apoio.Cenarios.cpfValido;
import static com.locgym.apoio.Cenarios.dadosAluno;
import static com.locgym.apoio.Cenarios.emailUnico;
import static com.locgym.apoio.Cenarios.novoAdministrador;
import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.TestcontainersConfig;
import com.locgym.TestcontainersConfig.BancoSuperusuario;
import com.locgym.apoio.CalendarioDeTeste;
import com.locgym.apoio.Cenarios.Admin;
import com.locgym.apoio.ClienteHttp;
import com.locgym.compartilhado.tenancy.DadosDeTeste;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cenário (hoje = segunda 2026-11-23): Ana e Bruno ATIVOS, Caio INATIVO. Horário seg 19:00 (P1) com aulas em 16/11
 * e 23/11; Ana pontual nas duas, Bruno atrasado em 16/11 e livre em 20/11. Um check-in EXCLUIDO e um CORRIGIDO.
 * Cobranças: Ana paga 05/11 (PIX) e 05/10 (DINHEIRO), uma PENDENTE e um abono; Bruno com duas ATRASADAS.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"locgym.outbox.relay-habilitado=false", "locgym.rotina-diaria.habilitada=false"})
@Import({TestcontainersConfig.class, CalendarioDeTeste.Config.class})
class RelatoriosIT {

    static final LocalDate HOJE = LocalDate.of(2026, 11, 23);
    static final LocalDate SEG_ANTERIOR = LocalDate.of(2026, 11, 16);

    @LocalServerPort int porta;
    @Autowired JsonMapper json;
    @Autowired BancoSuperusuario su;
    @Autowired CalendarioDeTeste calendario;

    ClienteHttp http;
    Admin admin;
    ClienteHttp ctx;
    UUID academia;
    UUID p1;
    UUID p2;
    UUID horario;
    UUID ana;
    UUID bruno;

    @BeforeEach
    void preparar() {
        calendario.definir(HOJE.atTime(20, 0));
        http = new ClienteHttp(porta, json);
        admin = novoAdministrador(http);
        ctx = comoAdmin(http, admin);
        academia = admin.academiaId();
        montarCenario(academia);
    }

    void montarCenario(UUID acad) {
        var jdbc = su.jdbc();
        UUID plano = DadosDeTeste.plano(jdbc, acad, "Mensal");
        p1 = DadosDeTeste.professor(jdbc, acad, "ATIVO");
        p2 = DadosDeTeste.professor(jdbc, acad, "ATIVO");
        ana = aluno(acad, "Ana", "ATIVO");
        bruno = aluno(acad, "Bruno", "ATIVO");
        UUID caio = aluno(acad, "Caio", "INATIVO");

        UUID mAna = DadosDeTeste.matricula(jdbc, acad, ana, plano, LocalDate.of(2026, 10, 5));
        UUID mBruno = DadosDeTeste.matricula(jdbc, acad, bruno, plano, LocalDate.of(2026, 9, 1));
        jdbc.update("update matricula set status = 'VENCIDA' where id = ?", mBruno);
        UUID mCaio = DadosDeTeste.matricula(jdbc, acad, caio, plano, LocalDate.of(2026, 8, 1));
        jdbc.update("update matricula set status = 'CANCELADA', motivo = 'saiu' where id = ?", mCaio);

        pago(DadosDeTeste.cobranca(jdbc, acad, mAna, ana, LocalDate.of(2026, 10, 5)), "2026-10-05", "DINHEIRO");
        pago(DadosDeTeste.cobranca(jdbc, acad, mAna, ana, LocalDate.of(2026, 11, 5)), "2026-11-05", "PIX");
        DadosDeTeste.cobranca(jdbc, acad, mAna, ana, LocalDate.of(2026, 12, 5));
        UUID abono = DadosDeTeste.cobranca(jdbc, acad, mAna, ana, LocalDate.of(2027, 1, 5));
        jdbc.update("update pagamento set status = 'CANCELADO', motivo_cancelamento = 'abono' where id = ?", abono);
        for (LocalDate inicio : new LocalDate[] {LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 1)}) {
            UUID c = DadosDeTeste.cobranca(jdbc, acad, mBruno, bruno, inicio);
            jdbc.update("update pagamento set status = 'ATRASADO' where id = ?", c);
        }

        horario = DadosDeTeste.horario(jdbc, acad, p1, 1, LocalTime.of(19, 0), LocalTime.of(20, 0), "Gi");
        UUID aula16 = DadosDeTeste.aula(jdbc, horario, SEG_ANTERIOR);
        UUID aula23 = DadosDeTeste.aula(jdbc, horario, HOJE);
        DadosDeTeste.checkin(jdbc, acad, ana, aula16, SEG_ANTERIOR, LocalTime.of(19, 0));
        UUID brunoAtrasado = DadosDeTeste.checkin(jdbc, acad, bruno, aula16, SEG_ANTERIOR, LocalTime.of(19, 20));
        jdbc.update("update checkin set pontualidade = 'ATRASADO' where id = ?", brunoAtrasado);
        UUID anaHoje = DadosDeTeste.checkin(jdbc, acad, ana, aula23, HOJE, LocalTime.of(19, 5));
        DadosDeTeste.checkin(jdbc, acad, bruno, null, LocalDate.of(2026, 11, 20), LocalTime.of(10, 0));
        UUID excluido = DadosDeTeste.checkin(jdbc, acad, bruno, aula23, HOJE, LocalTime.of(19, 1));
        jdbc.update("update checkin set status = 'EXCLUIDO', motivo = 'engano' where id = ?", excluido);
        UUID corrigido = DadosDeTeste.checkin(jdbc, acad, caio, null, LocalDate.of(2026, 11, 18), LocalTime.of(9, 0));
        jdbc.update("update checkin set status = 'CORRIGIDO', motivo = 'outra data', substituido_por = ? where id = ?",
                anaHoje, corrigido);

        // Depois de criadas as aulas, o horário muda de início e de professor: relatórios usam a cópia da aula.
        jdbc.update("update horario set inicio = '18:00', professor_id = ? where id = ?", p2, horario);
    }

    UUID aluno(UUID acad, String nome, String status) {
        UUID usuario = DadosDeTeste.usuario(su.jdbc(), emailUnico("rel"));
        UUID id = DadosDeTeste.aluno(su.jdbc(), usuario, acad, status);
        su.jdbc().update("update aluno set nome = ? where id = ?", nome, id);
        return id;
    }

    void pago(UUID cobranca, String data, String forma) {
        su.jdbc().update("update pagamento set status = 'PAGO', data_pagamento = cast(? as date), forma = ? where id = ?",
                data, forma, cobranca);
    }

    @Test
    void indicadoresContamPorStatus() {
        var r = ctx.get("/api/v1/relatorios/indicadores");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode c = r.corpo();
        assertThat(c.get("alunos").get("ativos").asLong()).isEqualTo(2);
        assertThat(c.get("alunos").get("inativos").asLong()).isEqualTo(1);
        assertThat(c.get("alunos").get("cancelados").asLong()).isZero();
        JsonNode m = c.get("matriculas");
        assertThat(m.get("PENDENTE").asLong()).isZero();
        assertThat(m.get("ATIVA").asLong()).isEqualTo(1);
        assertThat(m.get("VENCIDA").asLong()).isEqualTo(1);
        assertThat(m.get("SUSPENSA").asLong()).isZero();
        assertThat(m.get("CANCELADA").asLong()).isEqualTo(1);
        assertThat(c.get("inadimplentes").asLong()).isEqualTo(1);
        assertThat(c.get("cobrancas").get("pendentes").get("qtd").asLong()).isEqualTo(1);
        assertThat(c.get("cobrancas").get("pendentes").get("valor").decimalValue()).isEqualByComparingTo("150");
        assertThat(c.get("cobrancas").get("atrasadas").get("qtd").asLong()).isEqualTo(2);
        assertThat(c.get("cobrancas").get("atrasadas").get("valor").decimalValue()).isEqualByComparingTo("300");
        assertThat(c.get("recebidosNoMes").get("qtd").asLong()).isEqualTo(1);
        assertThat(c.get("recebidosNoMes").get("valor").decimalValue()).isEqualByComparingTo("150");
        assertThat(c.get("checkinsHoje").asLong()).isEqualTo(1);
        JsonNode serie = c.get("frequencia30Dias");
        assertThat(serie).hasSize(30);
        assertThat(serie.get(0).get("data").asString()).isEqualTo("2026-10-25");
        assertThat(serie.get(29).get("data").asString()).isEqualTo("2026-11-23");
        assertThat(serie.get(29).get("total").asLong()).isEqualTo(1);
    }

    @Test
    void frequenciaPorDiaPreencheDiasVazios() {
        var r = ctx.get("/api/v1/relatorios/frequencia?de=2026-11-17&ate=2026-11-23&agrupar=dia");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode linhas = r.corpo().get("linhas");
        assertThat(linhas).hasSize(7);
        assertThat(linhas.get(0).get("data").asString()).isEqualTo("2026-11-17");
        assertThat(linhas.get(0).get("total").asLong()).isZero();
        assertThat(linhas.get(3).get("data").asString()).isEqualTo("2026-11-20");
        assertThat(linhas.get(3).get("total").asLong()).isEqualTo(1);
        assertThat(linhas.get(3).get("livres").asLong()).isEqualTo(1);
        assertThat(linhas.get(6).get("total").asLong()).isEqualTo(1);
        assertThat(r.corpo().get("de").asString()).isEqualTo("2026-11-17");
        assertThat(r.corpo().get("agrupar").asString()).isEqualTo("dia");
    }

    @Test
    void ignoraCorrigidosExcluidosEAbonos() {
        JsonNode resumo = ctx.get("/api/v1/relatorios/frequencia?de=2026-11-01&ate=2026-11-23&agrupar=dia")
                .corpo().get("resumo");
        assertThat(resumo.get("total").asLong()).isEqualTo(4);
        assertThat(resumo.get("livres").asLong()).isEqualTo(1);
        assertThat(resumo.get("pontualidadePct").asDouble()).isEqualTo(66.7);

        JsonNode fin = ctx.get("/api/v1/relatorios/financeiro?de=2027-01-01&ate=2027-01-31").corpo();
        assertThat(fin.get("recebidos").get("qtd").asLong()).isZero();
        assertThat(fin.get("pendentes").get("qtd").asLong()).isEqualTo(1);
    }

    @Test
    void porHorarioUsaDadosDaAulaELinhaLivre() {
        var r = ctx.get("/api/v1/relatorios/frequencia?de=2026-11-01&ate=2026-11-23&agrupar=horario");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode linhas = r.corpo().get("linhas");
        assertThat(linhas).hasSize(2);
        JsonNode h = linhas.get(0);
        assertThat(h.get("horarioId").asString()).isEqualTo(horario.toString());
        assertThat(h.get("diaSemana").asInt()).isEqualTo(1);
        assertThat(h.get("inicio").asString()).isEqualTo("19:00");
        assertThat(h.get("fim").asString()).isEqualTo("20:00");
        assertThat(h.get("tipo").asString()).isEqualTo("Gi");
        assertThat(h.get("aulas").asLong()).isEqualTo(2);
        assertThat(h.get("presencas").asLong()).isEqualTo(3);
        assertThat(h.get("mediaPorAula").asDouble()).isEqualTo(1.5);
        assertThat(h.get("pontualidadePct").asDouble()).isEqualTo(66.7);
        JsonNode livre = linhas.get(1);
        assertThat(livre.get("horarioId").isNull()).isTrue();
        assertThat(livre.get("tipo").asString()).isEqualTo("Sem aula (livre)");
        assertThat(livre.get("presencas").asLong()).isEqualTo(1);
        assertThat(livre.get("pontualidadePct").isNull()).isTrue();
    }

    @Test
    void porProfessorUsaProfessorDaAula() {
        JsonNode linhas = ctx.get("/api/v1/relatorios/frequencia?de=2026-11-01&ate=2026-11-23&agrupar=professor")
                .corpo().get("linhas");

        assertThat(linhas).hasSize(1);
        assertThat(linhas.get(0).get("professorId").asString()).isEqualTo(p1.toString());
        assertThat(linhas.get(0).get("nome").asString()).startsWith("Prof ");
        assertThat(linhas.get(0).get("aulas").asLong()).isEqualTo(2);
        assertThat(linhas.get(0).get("presencas").asLong()).isEqualTo(3);
    }

    @Test
    void porAlunoOrdenadoEPaginado() {
        var r = ctx.get("/api/v1/relatorios/frequencia?de=2026-11-01&ate=2026-11-23&agrupar=aluno&pagina=1&tamanho=1");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.corpo().get("total").asLong()).isEqualTo(2);
        JsonNode linhas = r.corpo().get("linhas");
        assertThat(linhas).hasSize(1);
        JsonNode b = linhas.get(0);
        assertThat(b.get("nome").asString()).isEqualTo("Bruno");
        assertThat(b.get("alunoId").asString()).isEqualTo(bruno.toString());
        assertThat(b.get("total").asLong()).isEqualTo(2);
        assertThat(b.get("comAula").asLong()).isEqualTo(1);
        assertThat(b.get("pontuais").asLong()).isZero();
        assertThat(b.get("ultimoCheckin").asString()).isEqualTo("2026-11-20");

        JsonNode a = ctx.get("/api/v1/relatorios/frequencia?de=2026-11-01&ate=2026-11-23&agrupar=aluno")
                .corpo().get("linhas").get(0);
        assertThat(a.get("nome").asString()).isEqualTo("Ana");
        assertThat(a.get("pontuais").asLong()).isEqualTo(2);
    }

    @Test
    void financeiroPorFormaEPorDia() {
        var r = ctx.get("/api/v1/relatorios/financeiro?de=2026-10-01&ate=2026-11-23");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode rec = r.corpo().get("recebidos");
        assertThat(rec.get("qtd").asLong()).isEqualTo(2);
        assertThat(rec.get("valor").decimalValue()).isEqualByComparingTo("300");
        assertThat(rec.get("porForma")).hasSize(2);
        assertThat(rec.get("porForma").get(0).get("forma").asString()).isEqualTo("DINHEIRO");
        assertThat(rec.get("porDia")).hasSize(54);
        assertThat(rec.get("porDia").get(35).get("data").asString()).isEqualTo("2026-11-05");
        assertThat(rec.get("porDia").get(35).get("valor").decimalValue()).isEqualByComparingTo("150");
        assertThat(rec.get("porDia").get(0).get("valor").decimalValue()).isEqualByComparingTo("0");
        assertThat(r.corpo().get("atrasadas").get("qtd").asLong()).isEqualTo(2);

        JsonNode padrao = ctx.get("/api/v1/relatorios/financeiro").corpo();
        assertThat(padrao.get("de").asString()).isEqualTo("2026-11-01");
        assertThat(padrao.get("ate").asString()).isEqualTo("2026-11-23");
    }

    @Test
    void periodoInvalido400() {
        var r = ctx.get("/api/v1/relatorios/frequencia?de=2026-11-23&ate=2026-11-01&agrupar=dia");
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.texto("codigo")).isEqualTo("PERIODO_INVALIDO");
        var longo = ctx.get("/api/v1/relatorios/financeiro?de=2025-01-01&ate=2026-11-23");
        assertThat(longo.status()).isEqualTo(400);
        assertThat(longo.texto("codigo")).isEqualTo("PERIODO_INVALIDO");
    }

    @Test
    void agrupamentoInvalido400() {
        var r = ctx.get("/api/v1/relatorios/frequencia?agrupar=semana");
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.texto("codigo")).isEqualTo("AGRUPAMENTO_INVALIDO");
    }

    @Test
    void alunoNaoAcessa403() {
        String email = emailUnico("rel-aluno");
        ctx.post("/api/v1/alunos", dadosAluno("Diana", email, cpfValido()));
        var aluno = comoAluno(http, email, academia);
        assertThat(aluno.get("/api/v1/relatorios/indicadores").status()).isEqualTo(403);
    }

    @Test
    void relatoriosNaoVazamEntreAcademias() {
        Admin outro = novoAdministrador(http);
        montarCenario(outro.academiaId());

        JsonNode c = ctx.get("/api/v1/relatorios/indicadores").corpo();
        assertThat(c.get("alunos").get("ativos").asLong()).isEqualTo(2);
        assertThat(c.get("inadimplentes").asLong()).isEqualTo(1);
        assertThat(c.get("checkinsHoje").asLong()).isEqualTo(1);
        JsonNode freq = ctx.get("/api/v1/relatorios/frequencia?de=2026-11-01&ate=2026-11-23&agrupar=professor")
                .corpo().get("linhas");
        assertThat(freq).hasSize(1);
        assertThat(freq.get(0).get("presencas").asLong()).isEqualTo(3);
    }
}
