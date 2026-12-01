package com.locgym.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.TestcontainersConfig;
import com.locgym.TestcontainersConfig.BancoSuperusuario;
import com.locgym.apoio.ClienteHttp;
import com.locgym.compartilhado.tempo.Calendario;
import com.locgym.matricula.aplicacao.RotinaDiaria;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Único teste com o perfil {@code demo}: a carga sobe com a aplicação (ApplicationReadyEvent). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"locgym.outbox.relay-habilitado=false", "locgym.rotina-diaria.habilitada=false"})
@Import(TestcontainersConfig.class)
@ActiveProfiles("demo")
class CargaDemoIT {

    @LocalServerPort int porta;
    @Autowired JsonMapper json;
    @Autowired BancoSuperusuario su;
    @Autowired CargaDemo carga;
    @Autowired RotinaDiaria rotina;
    @Autowired Calendario calendario;

    ClienteHttp http;

    @BeforeEach
    void preparar() {
        http = new ClienteHttp(porta, json);
    }

    ClienteHttp entrar(String email, UUID academia, String perfil) {
        var r = http.post("/api/v1/auth/login", Map.of("email", email, "senha", CargaDemo.SENHA));
        assertThat(r.status()).as(email + ": " + r.corpo()).isEqualTo(200);
        assertThat(r.corpo().get("usuario").get("deveTrocarSenha").asBoolean()).isFalse();
        return http.comToken(r.texto("accessToken")).comContexto(academia, perfil);
    }

    Map<String, Long> contagens() {
        Map<String, Long> c = new LinkedHashMap<>();
        for (String t : List.of("academia", "usuario", "aluno", "professor", "plano", "matricula", "pagamento",
                "matricula_periodo", "horario", "aula", "checkin")) {
            c.put(t, su.jdbc().queryForObject("select count(*) from " + t, Long.class));
        }
        return c;
    }

    long daDemo(String tabela, String coluna) {
        return su.jdbc().queryForObject("select count(*) from " + tabela + " where " + coluna + " in (?, ?)", Long.class,
                CargaDemo.TATAME_NORTE, CargaDemo.EQUIPE_LITORAL);
    }

    @Test
    void carregaUmaVez() {
        // só as academias de demonstração: o ResetDemoIT, que divide este contexto, cria academias comuns
        assertThat(daDemo("academia", "id")).isEqualTo(2);
        assertThat(daDemo("aluno", "academia_id")).isEqualTo(37);
        assertThat(daDemo("horario", "academia_id")).isEqualTo(15);
        assertThat(daDemo("checkin", "academia_id")).isGreaterThan(200);
        assertThat(su.jdbc().queryForObject(
                "select count(distinct status) from matricula where academia_id = ?", Long.class,
                CargaDemo.TATAME_NORTE)).isEqualTo(5);
        assertThat(su.jdbc().queryForObject(
                "select count(*) from checkin where status in ('CORRIGIDO', 'EXCLUIDO')", Long.class))
                .isEqualTo(2);
        assertThat(su.jdbc().queryForObject(
                "select count(*) from notificacao where tipo = 'COBRANCA_ATRASADA' and canal = 'IN_APP'", Long.class))
                .isEqualTo(su.jdbc().queryForObject(
                        "select count(*) from pagamento where academia_id = ? and status = 'ATRASADO'", Long.class,
                        CargaDemo.TATAME_NORTE));
        assertThat(su.jdbc().queryForObject("select count(*) from notificacao where status = 'FALHOU'", Long.class))
                .isEqualTo(1);
        assertThat(su.jdbc().queryForObject("select count(*) from notificacao where criada_em > now()", Long.class))
                .isZero();
    }

    @Test
    void segundaExecucaoNaoMudaNada() {
        Map<String, Long> antes = contagens();
        assertThat(carga.carregar()).isFalse();
        assertThat(contagens()).isEqualTo(antes);
    }

    @Test
    void dadosCoerentesComARotinaDiaria() {
        Map<String, Long> antes = contagens();
        var r = rotina.executar();
        assertThat(r.falhas()).isZero();
        assertThat(r.periodosVerificados()).isZero();
        assertThat(r.cobrancasAtrasadas()).isZero();
        assertThat(r.matriculasVencidas()).isZero();
        assertThat(contagens()).isEqualTo(antes);
    }

    @Test
    void nadaNoFuturo() {
        assertThat(su.jdbc().queryForObject(
                "select count(*) from checkin where registrado_em > now()", Long.class)).isZero();
        assertThat(su.jdbc().queryForObject(
                "select count(*) from pagamento where data_pagamento > ?", Long.class, calendario.hoje())).isZero();
    }

    @Test
    void adminDemoEntraEVeIndicadores() {
        var admin = entrar("admin@tatame.example", CargaDemo.TATAME_NORTE, "ADMIN");
        var r = admin.get("/api/v1/relatorios/indicadores");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode c = r.corpo();
        assertThat(c.get("alunos").get("ativos").asLong()).isGreaterThanOrEqualTo(20);
        assertThat(c.get("inadimplentes").asLong()).isGreaterThanOrEqualTo(3);
        assertThat(c.get("recebidosNoMes").get("qtd").asLong()).isPositive();
        long diasComPresenca = 0;
        for (JsonNode d : c.get("frequencia30Dias")) {
            if (d.get("total").asLong() > 0) diasComPresenca++;
        }
        assertThat(diasComPresenca).isGreaterThan(10);
    }

    @Test
    void demonstracaoListaOsLoginsSemSenha() {
        var r = http.get("/api/v1/publico/demonstracao");
        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        JsonNode logins = r.corpo().get("logins");
        assertThat(logins).hasSize(4);
        assertThat(logins.get(0).get("email").asString()).isEqualTo("admin@tatame.example");
        assertThat(logins.get(0).get("papel").asString()).isEqualTo("ADMIN");
        assertThat(logins.get(0).get("descricao").asString()).isNotBlank();
        assertThat(r.corpo().toString()).doesNotContain(CargaDemo.SENHA);
    }

    @Test
    void evasaoTemAlunosParaContato() {
        var admin = entrar("admin@tatame.example", CargaDemo.TATAME_NORTE, "ADMIN");
        var r = admin.get("/api/v1/relatorios/evasao");
        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.corpo().size()).isGreaterThanOrEqualTo(2);
        assertThat(r.corpo().get(0).get("diasSemTreinar").asLong()).isGreaterThanOrEqualTo(25);
    }

    @Test
    void alunoDemoFazCheckinPorQr() {
        UUID ana = su.jdbc().queryForObject(
                "select a.id from aluno a join usuario u on u.id = a.usuario_id where u.email = 'aluno@tatame.example'",
                UUID.class);
        su.jdbc().update("delete from checkin where aluno_id = ? and data = ?", ana, calendario.hoje());
        var aluno = entrar("aluno@tatame.example", CargaDemo.TATAME_NORTE, "ALUNO");
        assertThat(aluno.get("/api/v1/eu/matriculas").corpo().get("vigente").get("status").asString())
                .isEqualTo("ATIVA");
        String token = aluno.get("/api/v1/eu/qr-checkin").texto("token");
        var admin = entrar("admin@tatame.example", CargaDemo.TATAME_NORTE, "ADMIN");

        var r = admin.post("/api/v1/checkins/qr", Map.of("token", token));
        if (r.status() == 409 && "AULA_AMBIGUA".equals(r.texto("codigo"))) {
            String horario = r.corpo().get("aulas").get(0).get("horarioId").asString();
            r = admin.post("/api/v1/checkins/qr", Map.of("token", token, "horarioId", horario));
        }
        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(201);
        assertThat(r.corpo().get("aluno").get("nome").asString()).isEqualTo("Ana Beatriz Souza");
        assertThat(r.corpo().get("alerta").isNull()).isTrue();
    }

    @Test
    void atrasadoApareceNaInadimplenciaComAlerta() {
        var admin = entrar("admin@tatame.example", CargaDemo.TATAME_NORTE, "ADMIN");
        var r = admin.get("/api/v1/inadimplencia?busca=Diego");
        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.corpo().get("total").asLong()).isEqualTo(1);
        var atrasado = entrar("atrasado@tatame.example", CargaDemo.TATAME_NORTE, "ALUNO");
        assertThat(atrasado.get("/api/v1/eu/cobrancas").corpo().get("situacao").get("tipo").asString())
                .isEqualTo("ATRASADO");
    }

    @Test
    void multiTemDoisVinculos() {
        var r = http.post("/api/v1/auth/login", Map.of("email", "multi@demo.example", "senha", CargaDemo.SENHA));
        assertThat(r.status()).isEqualTo(200);
        JsonNode vinculos = r.corpo().get("vinculos");
        assertThat(vinculos).hasSize(2);
        List<String> pares = new java.util.ArrayList<>();
        vinculos.forEach(v -> pares.add(v.get("academiaId").asString() + ":" + v.get("perfil").asString()));
        assertThat(pares).containsExactlyInAnyOrder(CargaDemo.TATAME_NORTE + ":ALUNO",
                CargaDemo.EQUIPE_LITORAL + ":ADMIN");
    }

    @Test
    void academiasIsoladas() {
        var litoral = entrar("multi@demo.example", CargaDemo.EQUIPE_LITORAL, "ADMIN");
        JsonNode c = litoral.get("/api/v1/relatorios/indicadores").corpo();
        assertThat(c.get("alunos").get("ativos").asLong()).isEqualTo(6);
        assertThat(c.get("inadimplentes").asLong()).isEqualTo(1);
        assertThat(litoral.get("/api/v1/alunos?tamanho=100").corpo().get("total").asLong()).isEqualTo(6);
    }
}
