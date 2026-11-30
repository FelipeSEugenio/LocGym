package com.locgym.relatorio;

import static com.locgym.apoio.Cenarios.comoAdmin;
import static com.locgym.apoio.Cenarios.emailUnico;
import static com.locgym.apoio.Cenarios.novoAdministrador;
import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.TestcontainersConfig;
import com.locgym.TestcontainersConfig.BancoSuperusuario;
import com.locgym.apoio.CalendarioDeTeste;
import com.locgym.apoio.Cenarios.Admin;
import com.locgym.apoio.ClienteHttp;
import com.locgym.compartilhado.tenancy.DadosDeTeste;
import java.nio.charset.StandardCharsets;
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
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Hoje = 2026-11-23. Ana treinou em 20/11; Bruno em 01/11; Caio (desde 01/11) e Fabi (desde 15/11) nunca;
 * Dani é INATIVA; a matrícula de Edu foi cancelada em 10/11.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"locgym.outbox.relay-habilitado=false", "locgym.rotina-diaria.habilitada=false",
                "locgym.notificacao.envio-habilitado=false", "locgym.notificacao.consumidor-habilitado=false"})
@Import({TestcontainersConfig.class, CalendarioDeTeste.Config.class})
class RelatoriosAvancadosIT {

    static final LocalDate HOJE = LocalDate.of(2026, 11, 23);

    @LocalServerPort int porta;
    @Autowired JsonMapper json;
    @Autowired BancoSuperusuario su;
    @Autowired CalendarioDeTeste calendario;

    ClienteHttp http;
    Admin admin;
    ClienteHttp ctx;
    UUID plano;
    UUID ana;

    @BeforeEach
    void preparar() {
        calendario.definir(HOJE.atTime(12, 0));
        http = new ClienteHttp(porta, json);
        admin = novoAdministrador(http);
        ctx = comoAdmin(http, admin);
        plano = DadosDeTeste.plano(su.jdbc(), admin.academiaId(), "Mensal");
        ana = aluno("Ana", "ATIVO", "ATIVA", LocalDate.of(2026, 10, 5), LocalDate.of(2026, 11, 20));
        aluno("Bruno", "ATIVO", "ATIVA", LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 1));
        aluno("Caio", "ATIVO", "ATIVA", LocalDate.of(2026, 11, 1), null);
        aluno("Dani", "INATIVO", "ATIVA", LocalDate.of(2026, 8, 1), null);
        UUID edu = aluno("Edu", "ATIVO", "CANCELADA", LocalDate.of(2026, 7, 1), null);
        aluno("Fabi", "ATIVO", "ATIVA", LocalDate.of(2026, 11, 15), null);
        UUID mEdu = su.jdbc().queryForObject("select id from matricula where aluno_id = ?", UUID.class, edu);
        su.jdbc().update("""
                insert into auditoria (id, academia_id, acao, entidade, entidade_id, ocorrido_em)
                values (?, ?, 'MATRICULA_CANCELADA', 'matricula', ?, timestamptz '2026-11-10 15:00:00-03')
                """, UUID.randomUUID(), admin.academiaId(), mEdu);
        UUID mAna = su.jdbc().queryForObject("select id from matricula where aluno_id = ?", UUID.class, ana);
        pago(DadosDeTeste.cobranca(su.jdbc(), admin.academiaId(), mAna, ana, LocalDate.of(2026, 10, 5)), "2026-10-05");
        pago(DadosDeTeste.cobranca(su.jdbc(), admin.academiaId(), mAna, ana, LocalDate.of(2026, 11, 5)), "2026-11-05");
    }

    UUID aluno(String nome, String status, String statusMatricula, LocalDate inicio, LocalDate ultimoCheckin) {
        UUID id = DadosDeTeste.aluno(su.jdbc(), DadosDeTeste.usuario(su.jdbc(), emailUnico("evasao")), admin.academiaId(),
                status);
        su.jdbc().update("update aluno set nome = ? where id = ?", nome, id);
        UUID m = DadosDeTeste.matricula(su.jdbc(), admin.academiaId(), id, plano, inicio);
        su.jdbc().update("update matricula set status = ?, motivo = ? where id = ?", statusMatricula,
                "CANCELADA".equals(statusMatricula) ? "saiu" : null, m);
        if (ultimoCheckin != null) {
            DadosDeTeste.checkin(su.jdbc(), admin.academiaId(), id, null, ultimoCheckin, LocalTime.of(10, 0));
        }
        return id;
    }

    void pago(UUID cobranca, String data) {
        su.jdbc().update("update pagamento set status = 'PAGO', data_pagamento = cast(? as date), forma = 'PIX' where id = ?",
                data, cobranca);
    }

    List<String> nomes(JsonNode linhas) {
        List<String> n = new ArrayList<>();
        linhas.forEach(l -> n.add(l.get("nome").asString()));
        return n;
    }

    ResponseEntity<byte[]> csv(String caminho) {
        return RestClient.create().get().uri("http://localhost:" + porta + caminho)
                .header("Authorization", "Bearer " + admin.token())
                .header("X-Academia-Id", admin.academiaId().toString()).header("X-Perfil", "ADMIN")
                .retrieve().toEntity(byte[].class);
    }

    @Test
    void evasaoListaQuemNaoTreinaHaNDias() {
        var r = ctx.get("/api/v1/relatorios/evasao?dias=14");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(nomes(r.corpo())).containsExactly("Bruno", "Caio");
        JsonNode bruno = r.corpo().get(0);
        assertThat(bruno.get("ultimoCheckin").asString()).isEqualTo("2026-11-01");
        assertThat(bruno.get("diasSemTreinar").asLong()).isEqualTo(22);
        assertThat(bruno.get("plano").asString()).isEqualTo("Mensal");
        assertThat(bruno.get("telefone").asString()).isEqualTo("11988887777");
        assertThat(r.corpo().get(1).get("ultimoCheckin").isNull()).isTrue();
        assertThat(r.corpo().get(1).get("diasSemTreinar").asLong()).isEqualTo(22);
    }

    @Test
    void evasaoPadraoE14DiasEMenosDiasIncluiMais() {
        assertThat(nomes(ctx.get("/api/v1/relatorios/evasao").corpo())).containsExactly("Bruno", "Caio");
        assertThat(nomes(ctx.get("/api/v1/relatorios/evasao?dias=5").corpo())).containsExactly("Bruno", "Caio", "Fabi");
    }

    @Test
    void evasaoDiasForaDoLimite400() {
        assertThat(ctx.get("/api/v1/relatorios/evasao?dias=0").texto("codigo")).isEqualTo("DIAS_INVALIDO");
        assertThat(ctx.get("/api/v1/relatorios/evasao?dias=181").status()).isEqualTo(400);
    }

    @Test
    void mensalTem12MesesComZeros() {
        var r = ctx.get("/api/v1/relatorios/mensal");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode meses = r.corpo();
        assertThat(meses).hasSize(12);
        assertThat(meses.get(0).get("mes").asString()).isEqualTo("2025-12");
        assertThat(meses.get(0).get("checkins").asLong()).isZero();
        JsonNode nov = meses.get(11);
        assertThat(nov.get("mes").asString()).isEqualTo("2026-11");
        assertThat(nov.get("recebidos").get("qtd").asLong()).isEqualTo(1);
        assertThat(nov.get("recebidos").get("valor").decimalValue()).isEqualByComparingTo("150");
        assertThat(nov.get("checkins").asLong()).isEqualTo(2);
        assertThat(nov.get("novasMatriculas").asLong()).isEqualTo(2);
        assertThat(nov.get("cancelamentos").asLong()).isEqualTo(1);
        JsonNode out = meses.get(10);
        assertThat(out.get("mes").asString()).isEqualTo("2026-10");
        assertThat(out.get("novasMatriculas").asLong()).isEqualTo(1);
        assertThat(out.get("recebidos").get("qtd").asLong()).isEqualTo(1);
    }

    @Test
    void csvFrequenciaPorAluno() {
        var r = csv("/api/v1/relatorios/frequencia.csv?agrupar=aluno&de=2026-11-01&ate=2026-11-23");

        assertThat(r.getHeaders().getContentType().toString()).startsWith("text/csv");
        assertThat(r.getHeaders().getContentDisposition().getFilename()).isEqualTo("frequencia-aluno-2026-11-01-a-2026-11-23.csv");
        byte[] b = r.getBody();
        assertThat(new byte[] {b[0], b[1], b[2]}).containsExactly(0xEF, 0xBB, 0xBF);
        String texto = new String(b, StandardCharsets.UTF_8).substring(1);
        assertThat(texto.split("\r\n")).containsExactly("Aluno;Presenças;Em aulas;Pontuais;Último check-in",
                "Ana;1;0;0;20/11/2026", "Bruno;1;0;0;01/11/2026");
    }

    @Test
    void csvRecebimentos() {
        var r = csv("/api/v1/relatorios/recebimentos.csv?de=2026-10-01&ate=2026-11-23");
        String texto = new String(r.getBody(), StandardCharsets.UTF_8).substring(1);
        assertThat(texto.split("\r\n")).containsExactly("Data;Aluno;Valor;Forma", "05/10/2026;Ana;150,00;PIX",
                "05/11/2026;Ana;150,00;PIX");
    }
}
