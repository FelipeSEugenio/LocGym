package com.locgym.pagamento;

import static com.locgym.apoio.Cenarios.comoAdmin;
import static com.locgym.apoio.Cenarios.comoAluno;
import static com.locgym.apoio.Cenarios.cpfValido;
import static com.locgym.apoio.Cenarios.dadosAluno;
import static com.locgym.apoio.Cenarios.emailUnico;
import static com.locgym.apoio.Cenarios.novoAdministrador;
import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.TestcontainersConfig;
import com.locgym.TestcontainersConfig.BancoSuperusuario;
import com.locgym.apoio.Cenarios.Admin;
import com.locgym.apoio.ClienteHttp;
import com.locgym.compartilhado.tenancy.DadosDeTeste;
import com.locgym.pagamento.aplicacao.AssinaturaWebhook;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** PIX simulado: geração só da cobrança mais antiga, webhook assinado e idempotente, simulador (perfil dev). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"locgym.outbox.relay-habilitado=false", "locgym.rotina-diaria.habilitada=false",
                "locgym.notificacao.envio-habilitado=false", "locgym.notificacao.consumidor-habilitado=false",
                "locgym.pagamento.segredo-webhook=" + PagamentoOnlineIT.SEGREDO})
@Import(TestcontainersConfig.class)
@ActiveProfiles("dev")
class PagamentoOnlineIT {

    static final String SEGREDO = "segredo-do-webhook-de-teste-com-32+";
    static final LocalDate HOJE = LocalDate.now(ZoneId.of("America/Sao_Paulo"));

    @LocalServerPort int porta;
    @Autowired JsonMapper json;
    @Autowired BancoSuperusuario su;

    ClienteHttp http;
    Admin admin;
    ClienteHttp ctx;
    UUID plano;
    UUID aluno;
    ClienteHttp portal;
    final AssinaturaWebhook assinatura = new AssinaturaWebhook(SEGREDO);

    @BeforeEach
    void preparar() {
        http = new ClienteHttp(porta, json);
        admin = novoAdministrador(http);
        ctx = comoAdmin(http, admin);
        plano = DadosDeTeste.plano(su.jdbc(), admin.academiaId(), "Mensal");
        String email = emailUnico("pix");
        aluno = UUID.fromString(ctx.post("/api/v1/alunos", dadosAluno("Ana Lima", email, cpfValido())).texto("id"));
        portal = comoAluno(http, email, admin.academiaId());
    }

    /** Matrícula PENDENTE começando hoje, com a primeira cobrança em aberto. */
    UUID[] matriculaPendente(UUID alunoId) {
        UUID m = DadosDeTeste.matricula(su.jdbc(), admin.academiaId(), alunoId, plano, HOJE);
        su.jdbc().update("update matricula set status = 'PENDENTE', vigente_ate = data_inicio where id = ?", m);
        UUID c = DadosDeTeste.cobranca(su.jdbc(), admin.academiaId(), m, alunoId, HOJE);
        return new UUID[] {m, c};
    }

    ClienteHttp.Resposta gerar(ClienteHttp cliente, UUID cobranca) {
        return cliente.post("/api/v1/eu/cobrancas/" + cobranca + "/pix", Map.of());
    }

    int webhook(String corpo, String assinaturaHeader) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (assinaturaHeader != null) h.set("X-Assinatura", assinaturaHeader);
        return RestClient.create().post().uri("http://localhost:" + porta + "/api/v1/webhooks/pagamentos/simulado")
                .headers(x -> x.addAll(h)).body(corpo).exchange((req, res) -> res.getStatusCode().value());
    }

    String corpoPago(String idExterno) {
        return json.writeValueAsString(Map.of("idExterno", idExterno, "status", "PAGO", "pagoEm", Instant.now().toString()));
    }

    String resultado(String corpo) {
        String assinado = assinatura.assinar(corpo);
        return RestClient.create().post().uri("http://localhost:" + porta + "/api/v1/webhooks/pagamentos/simulado")
                .contentType(MediaType.APPLICATION_JSON).header("X-Assinatura", assinado).body(corpo)
                .retrieve().body(Map.class).get("resultado").toString();
    }

    String status(String tabela, UUID id) {
        return su.jdbc().queryForObject("select status from " + tabela + " where id = ?", String.class, id);
    }

    @Test
    void geraPixDaMaisAntigaEDevolveOMesmo() {
        UUID[] mc = matriculaPendente(aluno);

        var r = gerar(portal, mc[1]);

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(201);
        String codigo = r.texto("copiaECola");
        assertThat(codigo).startsWith("000201").contains("br.gov.bcb.pix").contains("5406150.00").contains("6304");
        assertThat(r.corpo().get("valor").decimalValue()).isEqualByComparingTo("150");
        assertThat(r.corpo().get("simulavel").asBoolean()).isTrue();
        assertThat(Instant.parse(r.texto("expiraEm"))).isAfter(Instant.now().plusSeconds(29 * 60));
        assertThat(gerar(portal, mc[1]).texto("idExterno")).isEqualTo(r.texto("idExterno"));
    }

    @Test
    void foraDeOrdemOuFechada409() {
        UUID[] mc = matriculaPendente(aluno);
        UUID seguinte = DadosDeTeste.cobranca(su.jdbc(), admin.academiaId(), mc[0], aluno, HOJE.plusMonths(1));
        var fora = gerar(portal, seguinte);
        assertThat(fora.status()).isEqualTo(409);
        assertThat(fora.texto("codigo")).isEqualTo("COBRANCA_FORA_DE_ORDEM");

        su.jdbc().update("update pagamento set status = 'PAGO', data_pagamento = current_date, forma = 'PIX' where id = ?",
                mc[1]);
        var fechada = gerar(portal, mc[1]);
        assertThat(fechada.status()).isEqualTo(409);
        assertThat(fechada.texto("codigo")).isEqualTo("COBRANCA_NAO_ABERTA");
    }

    @Test
    void cobrancaDeOutroAluno404() {
        UUID outro = DadosDeTeste.aluno(su.jdbc(), DadosDeTeste.usuario(su.jdbc(), emailUnico("pix")), admin.academiaId(),
                "ATIVO");
        UUID[] mc = matriculaPendente(outro);
        assertThat(gerar(portal, mc[1]).status()).isEqualTo(404);
    }

    @Test
    void webhookSemAssinaturaValida401() {
        UUID[] mc = matriculaPendente(aluno);
        String idExterno = gerar(portal, mc[1]).texto("idExterno");
        String corpo = corpoPago(idExterno);

        assertThat(webhook(corpo, null)).isEqualTo(401);
        assertThat(webhook(corpo, "sha256=" + "0".repeat(64))).isEqualTo(401);
        assertThat(webhook(corpo, assinatura.assinar(corpo.replace("PAGO", "PAGA")))).isEqualTo(401);
        assertThat(status("pagamento", mc[1])).isEqualTo("PENDENTE");
    }

    @Test
    void webhookQuitaAtivaMatriculaEERepetidoNaoDuplica() {
        UUID[] mc = matriculaPendente(aluno);
        String idExterno = gerar(portal, mc[1]).texto("idExterno");
        String corpo = corpoPago(idExterno);

        assertThat(resultado(corpo)).isEqualTo("CONFIRMADO");
        assertThat(status("pagamento", mc[1])).isEqualTo("PAGO");
        assertThat(su.jdbc().queryForObject("select forma from pagamento where id = ?", String.class, mc[1])).isEqualTo("PIX");
        assertThat(status("matricula", mc[0])).isEqualTo("ATIVA");
        assertThat(su.jdbc().queryForObject("select status from pagamento_online where id_externo = ?", String.class,
                idExterno)).isEqualTo("PAGO");

        assertThat(resultado(corpo)).isEqualTo("JA_PROCESSADO");
        assertThat(su.jdbc().queryForObject("select count(*) from auditoria where acao = 'PAGAMENTO_REGISTRADO' "
                + "and entidade_id = ?", Integer.class, mc[1])).isEqualTo(1);
        assertThat(su.jdbc().queryForObject("select count(*) from auditoria where acao = 'PAGAMENTO_ONLINE_CONFIRMADO'"
                + " and academia_id = ?", Integer.class, admin.academiaId())).isEqualTo(1);
    }

    @Test
    void cobrancaJaQuitadaPorOutroMeio() {
        UUID[] mc = matriculaPendente(aluno);
        String idExterno = gerar(portal, mc[1]).texto("idExterno");
        var manual = ctx.post("/api/v1/cobrancas/" + mc[1] + "/pagamento",
                Map.of("dataPagamento", HOJE.toString(), "forma", "DINHEIRO"));
        assertThat(manual.status()).as(manual.corpo().toString()).isEqualTo(200);

        assertThat(resultado(corpoPago(idExterno))).isEqualTo("COBRANCA_JA_QUITADA");
        assertThat(su.jdbc().queryForObject("select forma from pagamento where id = ?", String.class, mc[1]))
                .isEqualTo("DINHEIRO");
        assertThat(su.jdbc().queryForObject("select status from pagamento_online where id_externo = ?", String.class,
                idExterno)).isEqualTo("PAGO");
    }

    @Test
    void pixReabertoAindaAceitaPagamentoFeitoDentroDaValidade() {
        UUID[] mc = matriculaPendente(aluno);
        String idExterno = gerar(portal, mc[1]).texto("idExterno");
        su.jdbc().update("update pagamento_online set status = 'EXPIRADO', expira_em = now() - interval '1 minute' "
                + "where id_externo = ?", idExterno);
        Instant pagoEm = Instant.now().minusSeconds(10 * 60);
        String corpo = json.writeValueAsString(Map.of("idExterno", idExterno, "status", "PAGO", "pagoEm", pagoEm.toString()));

        assertThat(resultado(corpo)).isEqualTo("CONFIRMADO");
        assertThat(status("pagamento", mc[1])).isEqualTo("PAGO");
    }

    @Test
    void pagamentoForaDaValidadeFicaRegistradoParaConciliacao() {
        UUID[] mc = matriculaPendente(aluno);
        String idExterno = gerar(portal, mc[1]).texto("idExterno");
        su.jdbc().update("update pagamento_online set expira_em = now() - interval '10 minutes' where id_externo = ?",
                idExterno);

        assertThat(resultado(corpoPago(idExterno))).isEqualTo("EXPIRADO");
        assertThat(status("pagamento", mc[1])).isEqualTo("PENDENTE");
        assertThat(su.jdbc().queryForObject("select count(*) from auditoria where acao = 'PAGAMENTO_ONLINE_CONFIRMADO' "
                + "and academia_id = ? and depois->>'resultado' = 'EXPIRADO' and depois->>'pagoEm' is not null",
                Integer.class, admin.academiaId())).isEqualTo(1);
    }

    @Test
    void statusDoPixSoDoProprioAluno() {
        UUID[] mc = matriculaPendente(aluno);
        String idExterno = gerar(portal, mc[1]).texto("idExterno");
        assertThat(portal.get("/api/v1/eu/pix/" + idExterno).texto("status")).isEqualTo("CRIADO");

        resultado(corpoPago(idExterno));
        assertThat(portal.get("/api/v1/eu/pix/" + idExterno).texto("status")).isEqualTo("PAGO");

        String emailOutro = emailUnico("pix");
        ctx.post("/api/v1/alunos", dadosAluno("Outro Aluno", emailOutro, cpfValido()));
        var outro = comoAluno(http, emailOutro, admin.academiaId());
        assertThat(outro.get("/api/v1/eu/pix/" + idExterno).status()).isEqualTo(404);
    }

    @Test
    void webhookComPagoEmInvalido400() {
        UUID[] mc = matriculaPendente(aluno);
        String idExterno = gerar(portal, mc[1]).texto("idExterno");
        String corpo = json.writeValueAsString(Map.of("idExterno", idExterno, "status", "PAGO", "pagoEm", "ontem"));
        assertThat(webhook(corpo, assinatura.assinar(corpo))).isEqualTo(400);
        assertThat(status("pagamento", mc[1])).isEqualTo("PENDENTE");
    }

    @Test
    void idExternoDesconhecido404() {
        String corpo = corpoPago("NAOEXISTE");
        assertThat(webhook(corpo, assinatura.assinar(corpo))).isEqualTo(404);
    }

    @Test
    void simuladorConfirmaSoOPixDoProprioAluno() {
        UUID[] mc = matriculaPendente(aluno);
        String idExterno = gerar(portal, mc[1]).texto("idExterno");

        Admin outroAdmin = novoAdministrador(http);
        String emailOutro = emailUnico("pix");
        comoAdmin(http, outroAdmin).post("/api/v1/alunos", dadosAluno("Outro", emailOutro, cpfValido()));
        var outroPortal = comoAluno(http, emailOutro, outroAdmin.academiaId());
        assertThat(outroPortal.post("/api/v1/eu/pix/" + idExterno + "/simular-pagamento", Map.of()).status())
                .isEqualTo(404);
        assertThat(status("pagamento", mc[1])).isEqualTo("PENDENTE");

        var r = portal.post("/api/v1/eu/pix/" + idExterno + "/simular-pagamento", Map.of());
        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.texto("resultado")).isEqualTo("CONFIRMADO");
        assertThat(status("pagamento", mc[1])).isEqualTo("PAGO");
    }
}
