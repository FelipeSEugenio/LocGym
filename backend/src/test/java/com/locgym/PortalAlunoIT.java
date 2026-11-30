package com.locgym;

import static com.locgym.apoio.Cenarios.comoAdmin;
import static com.locgym.apoio.Cenarios.comoAluno;
import static com.locgym.apoio.Cenarios.cpfValido;
import static com.locgym.apoio.Cenarios.dadosAluno;
import static com.locgym.apoio.Cenarios.emailUnico;
import static com.locgym.apoio.Cenarios.novoAdministrador;
import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.TestcontainersConfig.BancoSuperusuario;
import com.locgym.apoio.CalendarioDeTeste;
import com.locgym.apoio.Cenarios.Admin;
import com.locgym.apoio.ClienteHttp;
import com.locgym.compartilhado.tenancy.DadosDeTeste;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Portal do aluno: {@code /api/v1/eu/*} só mostra dados do aluno logado. Hoje = segunda 2026-11-23. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"locgym.outbox.relay-habilitado=false", "locgym.rotina-diaria.habilitada=false"})
@Import({TestcontainersConfig.class, CalendarioDeTeste.Config.class})
class PortalAlunoIT {

    static final LocalDate HOJE = LocalDate.of(2026, 11, 23);

    @LocalServerPort int porta;
    @Autowired JsonMapper json;
    @Autowired BancoSuperusuario su;
    @Autowired CalendarioDeTeste calendario;

    ClienteHttp http;
    Admin admin;
    UUID academia;
    UUID plano;
    UUID professor;
    UUID alunoA;
    ClienteHttp portalA;
    UUID alunoB;
    ClienteHttp portalB;

    @BeforeEach
    void preparar() {
        calendario.definir(HOJE.atTime(12, 0));
        http = new ClienteHttp(porta, json);
        admin = novoAdministrador(http);
        academia = admin.academiaId();
        plano = DadosDeTeste.plano(su.jdbc(), academia, "Mensal");
        professor = DadosDeTeste.professor(su.jdbc(), academia, "ATIVO");
        String emailA = emailUnico("portal-a");
        alunoA = UUID.fromString(comoAdmin(http, admin).post("/api/v1/alunos",
                dadosAluno("Ana Lima", emailA, cpfValido())).texto("id"));
        portalA = comoAluno(http, emailA, academia);
        String emailB = emailUnico("portal-b");
        alunoB = UUID.fromString(comoAdmin(http, admin).post("/api/v1/alunos",
                dadosAluno("Bruno Reis", emailB, cpfValido())).texto("id"));
        portalB = comoAluno(http, emailB, academia);
    }

    UUID matricula(UUID aluno, String status, LocalDate inicio) {
        UUID m = DadosDeTeste.matricula(su.jdbc(), academia, aluno, plano, inicio);
        su.jdbc().update("update matricula set status = ?, motivo = ? where id = ?", status,
                "CANCELADA".equals(status) ? "mudou de cidade" : null, m);
        return m;
    }

    UUID cobranca(UUID matricula, UUID aluno, LocalDate inicio, String status) {
        UUID c = DadosDeTeste.cobranca(su.jdbc(), academia, matricula, aluno, inicio);
        switch (status) {
            case "PAGO" -> su.jdbc().update(
                    "update pagamento set status = 'PAGO', data_pagamento = vencimento, forma = 'PIX' where id = ?", c);
            case "ATRASADO" -> su.jdbc().update("update pagamento set status = 'ATRASADO' where id = ?", c);
            case "CANCELADO" -> su.jdbc().update(
                    "update pagamento set status = 'CANCELADO', motivo_cancelamento = 'abono' where id = ?", c);
            default -> { }
        }
        return c;
    }

    @Test
    void matriculasDoAlunoLogado() {
        matricula(alunoA, "CANCELADA", LocalDate.of(2026, 5, 1));
        matricula(alunoA, "ATIVA", LocalDate.of(2026, 11, 10));

        var r = portalA.get("/api/v1/eu/matriculas");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode v = r.corpo().get("vigente");
        assertThat(v.get("status").asString()).isEqualTo("ATIVA");
        assertThat(v.get("dataInicio").asString()).isEqualTo("2026-11-10");
        assertThat(v.get("vigenteAte").asString()).isEqualTo("2026-12-10");
        assertThat(v.get("planoNome").asString()).isEqualTo("Mensal");
        assertThat(v.get("valor").decimalValue()).isEqualByComparingTo("150.00");
        assertThat(v.get("periodicidade").asString()).isEqualTo("MENSAL");
        assertThat(r.corpo().get("anteriores")).hasSize(1);
        JsonNode anterior = r.corpo().get("anteriores").get(0);
        assertThat(anterior.get("status").asString()).isEqualTo("CANCELADA");
        assertThat(anterior.get("motivo").asString()).isEqualTo("mudou de cidade");
    }

    @Test
    void cobrancasComSituacaoAtrasado() {
        UUID m = matricula(alunoA, "ATIVA", LocalDate.of(2026, 9, 1));
        cobranca(m, alunoA, LocalDate.of(2026, 9, 1), "PAGO");
        cobranca(m, alunoA, LocalDate.of(2026, 10, 1), "ATRASADO");
        cobranca(m, alunoA, LocalDate.of(2026, 11, 1), "ATRASADO");
        cobranca(m, alunoA, LocalDate.of(2026, 12, 1), "PENDENTE");
        UUID mb = matricula(alunoB, "ATIVA", LocalDate.of(2026, 11, 1));
        cobranca(mb, alunoB, LocalDate.of(2026, 11, 1), "ATRASADO");

        var r = portalA.get("/api/v1/eu/cobrancas?pagina=0&tamanho=20");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode s = r.corpo().get("situacao");
        assertThat(s.get("tipo").asString()).isEqualTo("ATRASADO");
        assertThat(s.get("vencimentoMaisAntigo").asString()).isEqualTo("2026-10-01");
        assertThat(s.get("diasDeAtraso").asInt()).isEqualTo(53);
        assertThat(s.get("proxima").get("vencimento").asString()).isEqualTo("2026-10-01");
        assertThat(s.get("proxima").get("id").asString()).isEqualTo(r.corpo().get("itens").get(2).get("id").asString());
        assertThat(r.corpo().get("total").asLong()).isEqualTo(4);
        assertThat(vencimentos(r.corpo().get("itens")))
                .containsExactly("2026-12-01", "2026-11-01", "2026-10-01", "2026-09-01");
        JsonNode paga = r.corpo().get("itens").get(3);
        assertThat(paga.get("status").asString()).isEqualTo("PAGO");
        assertThat(paga.get("forma").asString()).isEqualTo("PIX");
        assertThat(paga.get("dataPagamento").asString()).isEqualTo("2026-09-01");
    }

    @Test
    void situacaoPendenteSoComVencimentoEmAte7Dias() {
        UUID m = matricula(alunoA, "ATIVA", LocalDate.of(2026, 11, 30));
        cobranca(m, alunoA, HOJE.plusDays(7), "PENDENTE");
        assertThat(portalA.get("/api/v1/eu/cobrancas").corpo().get("situacao").get("tipo").asString())
                .isEqualTo("PENDENTE");

        su.jdbc().update("update pagamento set vencimento = ? where matricula_id = ?", HOJE.plusDays(8), m);
        JsonNode s = portalA.get("/api/v1/eu/cobrancas").corpo().get("situacao");
        assertThat(s.get("tipo").asString()).isEqualTo("EM_DIA");
        assertThat(s.get("proxima").get("vencimento").asString()).isEqualTo(HOJE.plusDays(8).toString());
        assertThat(s.get("proxima").get("valor").decimalValue()).isEqualByComparingTo("150.00");
    }

    @Test
    void horariosSoAtivosOrdenados() {
        DadosDeTeste.horario(su.jdbc(), academia, professor, 3, LocalTime.of(7, 0), LocalTime.of(8, 0), "No-Gi");
        DadosDeTeste.horario(su.jdbc(), academia, professor, 1, LocalTime.of(19, 0), LocalTime.of(20, 0), "Gi");
        DadosDeTeste.horario(su.jdbc(), academia, professor, 1, LocalTime.of(7, 0), LocalTime.of(8, 0), "Gi manhã");
        UUID inativo = DadosDeTeste.horario(su.jdbc(), academia, professor, 2, LocalTime.of(7, 0),
                LocalTime.of(8, 0), "Inativo");
        su.jdbc().update("update horario set status = 'INATIVO' where id = ?", inativo);

        var r = portalA.get("/api/v1/eu/horarios");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        List<String> tipos = new ArrayList<>();
        r.corpo().forEach(h -> tipos.add(h.get("tipo").asString()));
        assertThat(tipos).containsExactly("Gi manhã", "Gi", "No-Gi");
        JsonNode primeiro = r.corpo().get(0);
        assertThat(primeiro.get("diaSemana").asInt()).isEqualTo(1);
        assertThat(primeiro.get("inicio").asString()).isEqualTo("07:00");
        assertThat(primeiro.get("fim").asString()).isEqualTo("08:00");
        assertThat(primeiro.get("professorNome").asString()).startsWith("Prof ");
    }

    @Test
    void checkinsSoAtivosComResumo() {
        UUID horario = DadosDeTeste.horario(su.jdbc(), academia, professor, 1, LocalTime.of(19, 0),
                LocalTime.of(20, 0), "Gi");
        UUID aula = DadosDeTeste.aula(su.jdbc(), horario, HOJE.minusDays(7));
        DadosDeTeste.checkin(su.jdbc(), academia, alunoA, aula, HOJE.minusDays(7), LocalTime.of(19, 2));
        DadosDeTeste.checkin(su.jdbc(), academia, alunoA, null, HOJE.minusDays(2), LocalTime.of(10, 0));
        UUID excluido = DadosDeTeste.checkin(su.jdbc(), academia, alunoA, null, HOJE.minusDays(3),
                LocalTime.of(10, 0));
        su.jdbc().update("update checkin set status = 'EXCLUIDO', motivo = 'engano' where id = ?", excluido);
        DadosDeTeste.checkin(su.jdbc(), academia, alunoB, aula, HOJE.minusDays(7), LocalTime.of(19, 1));

        var r = portalA.get("/api/v1/eu/checkins?tamanho=1");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.corpo().get("total").asLong()).isEqualTo(2);
        assertThat(r.corpo().get("itens")).hasSize(1);
        JsonNode livre = r.corpo().get("itens").get(0);
        assertThat(livre.get("data").asString()).isEqualTo(HOJE.minusDays(2).toString());
        assertThat(livre.get("hora").asString()).isEqualTo("10:00");
        assertThat(livre.get("tipo").isNull()).isTrue();
        assertThat(livre.get("aulaInicio").isNull()).isTrue();
        assertThat(livre.get("pontualidade").isNull()).isTrue();
        JsonNode resumo = r.corpo().get("resumo");
        assertThat(resumo.get("total").asInt()).isEqualTo(2);
        assertThat(resumo.get("comAula").asInt()).isEqualTo(1);
        assertThat(resumo.get("pontuais").asInt()).isEqualTo(1);

        JsonNode comAula = portalA.get("/api/v1/eu/checkins?pagina=1&tamanho=1").corpo().get("itens").get(0);
        assertThat(comAula.get("tipo").asString()).isEqualTo("Gi");
        assertThat(comAula.get("aulaInicio").asString()).isEqualTo("19:00");
        assertThat(comAula.get("professorNome").asString()).startsWith("Prof ");
        assertThat(comAula.get("origem").asString()).isEqualTo("QR");
        assertThat(comAula.get("pontualidade").asString()).isEqualTo("PONTUAL");
    }

    @Test
    void padraoSaoOsUltimos30DiasIncluindoHoje() {
        DadosDeTeste.checkin(su.jdbc(), academia, alunoA, null, HOJE.minusDays(29), LocalTime.of(10, 0));
        DadosDeTeste.checkin(su.jdbc(), academia, alunoA, null, HOJE.minusDays(30), LocalTime.of(10, 0));

        var r = portalA.get("/api/v1/eu/checkins");

        assertThat(r.corpo().get("resumo").get("total").asInt()).isEqualTo(1);
        assertThat(r.corpo().get("itens").get(0).get("data").asString()).isEqualTo(HOJE.minusDays(29).toString());
    }

    @Test
    void alunoSoVeOsProprios() {
        UUID m = matricula(alunoA, "ATIVA", LocalDate.of(2026, 11, 1));
        cobranca(m, alunoA, LocalDate.of(2026, 11, 1), "ATRASADO");
        DadosDeTeste.checkin(su.jdbc(), academia, alunoA, null, HOJE, LocalTime.of(10, 0));

        assertThat(portalB.get("/api/v1/eu/matriculas").corpo().get("vigente").isNull()).isTrue();
        assertThat(portalB.get("/api/v1/eu/cobrancas").corpo().get("total").asLong()).isZero();
        assertThat(portalB.get("/api/v1/eu/checkins").corpo().get("total").asLong()).isZero();
        assertThat(portalB.get("/api/v1/eu/cobrancas").corpo().get("situacao").get("tipo").asString())
                .isEqualTo("EM_DIA");
    }

    @Test
    void alunoSemMatricula() {
        var mats = portalA.get("/api/v1/eu/matriculas");
        assertThat(mats.status()).isEqualTo(200);
        assertThat(mats.corpo().get("vigente").isNull()).isTrue();
        assertThat(mats.corpo().get("anteriores")).isEmpty();
        var cob = portalA.get("/api/v1/eu/cobrancas");
        assertThat(cob.status()).isEqualTo(200);
        assertThat(cob.corpo().get("situacao").get("tipo").asString()).isEqualTo("EM_DIA");
        assertThat(cob.corpo().get("situacao").get("proxima").isNull()).isTrue();
        assertThat(cob.corpo().get("itens")).isEmpty();
        assertThat(portalA.get("/api/v1/eu/horarios").corpo()).isEmpty();
    }

    @Test
    void adminSemVinculoDeAluno403() {
        var ctx = comoAdmin(http, admin);
        assertThat(ctx.get("/api/v1/eu/matriculas").status()).isEqualTo(403);
        assertThat(ctx.get("/api/v1/eu/cobrancas").status()).isEqualTo(403);
        assertThat(ctx.get("/api/v1/eu/horarios").status()).isEqualTo(403);
        assertThat(ctx.get("/api/v1/eu/checkins").status()).isEqualTo(403);
    }

    static List<String> vencimentos(JsonNode itens) {
        List<String> v = new ArrayList<>();
        itens.forEach(i -> v.add(i.get("vencimento").asString()));
        return v;
    }
}
