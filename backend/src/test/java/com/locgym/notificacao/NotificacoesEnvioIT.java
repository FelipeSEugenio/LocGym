package com.locgym.notificacao;

import static com.locgym.apoio.Cenarios.comoAdmin;
import static com.locgym.apoio.Cenarios.comoAluno;
import static com.locgym.apoio.Cenarios.cpfValido;
import static com.locgym.apoio.Cenarios.dadosAcademia;
import static com.locgym.apoio.Cenarios.dadosAluno;
import static com.locgym.apoio.Cenarios.emailUnico;
import static com.locgym.apoio.Cenarios.novoAdministrador;
import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.TestcontainersConfig;
import com.locgym.TestcontainersConfig.BancoSuperusuario;
import com.locgym.apoio.Cenarios.Admin;
import com.locgym.apoio.ClienteHttp;
import com.locgym.notificacao.aplicacao.CanalNotificacao;
import com.locgym.notificacao.aplicacao.FalhaDeEnvio;
import com.locgym.notificacao.aplicacao.ServicoEnvio;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.json.JsonMapper;

/** Envio dos avisos externos (canal falso), retentativa, reenvio pelo admin e avisos do aluno. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"locgym.outbox.relay-habilitado=false", "locgym.rotina-diaria.habilitada=false",
                "locgym.notificacao.envio-habilitado=false", "locgym.notificacao.consumidor-habilitado=false"})
@Import({TestcontainersConfig.class, NotificacoesEnvioIT.CanalDeTeste.class})
class NotificacoesEnvioIT {

    /** Canal falso: grava os envios e falha quando {@code falha} está definido. */
    static class CanalFalso implements CanalNotificacao {
        final List<String> enviados = new ArrayList<>();
        RuntimeException falha;
        String falharSoPara;

        @Override
        public void enviar(String destino, String texto) {
            if (falha != null && (falharSoPara == null || falharSoPara.equals(destino))) {
                throw falha;
            }
            enviados.add(destino + "|" + texto);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class CanalDeTeste {
        @Bean
        @Primary
        CanalFalso canalFalso() {
            return new CanalFalso();
        }
    }

    @LocalServerPort int porta;
    @Autowired JsonMapper json;
    @Autowired BancoSuperusuario su;
    @Autowired ServicoEnvio envio;
    @Autowired CanalFalso canal;

    ClienteHttp http;
    Admin admin;
    ClienteHttp ctx;
    UUID alunoA;
    ClienteHttp portalA;
    UUID alunoB;

    @BeforeEach
    void preparar() {
        canal.enviados.clear();
        canal.falha = null;
        canal.falharSoPara = null;
        http = new ClienteHttp(porta, json);
        admin = novoAdministrador(http);
        ctx = comoAdmin(http, admin);
        String email = emailUnico("aviso");
        alunoA = UUID.fromString(ctx.post("/api/v1/alunos", dadosAluno("Ana Lima", email, cpfValido())).texto("id"));
        portalA = comoAluno(http, email, admin.academiaId());
        alunoB = UUID.fromString(ctx.post("/api/v1/alunos",
                dadosAluno("Bruno Reis", emailUnico("aviso"), cpfValido())).texto("id"));
    }

    UUID notificacao(UUID aluno, String canalNome, String status, String destino, int tentativas, Instant proxima,
                     Instant criada) {
        UUID id = UUID.randomUUID();
        su.jdbc().update("""
                insert into notificacao (id, academia_id, aluno_id, evento_id, tipo, canal, destino, mensagem, status,
                                         tentativas, proxima_tentativa, criada_em, enviada_em, ultimo_erro)
                values (?, ?, ?, ?, 'COBRANCA_ATRASADA', ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, admin.academiaId(), aluno, UUID.randomUUID(), canalNome, destino, "Mensagem " + id, status,
                tentativas, proxima == null ? null : Timestamp.from(proxima), Timestamp.from(criada),
                "ENVIADA".equals(status) ? Timestamp.from(criada) : null, "FALHOU".equals(status) ? "400" : null);
        return id;
    }

    UUID pendente(String destino, int tentativas) {
        return notificacao(alunoA, "WHATSAPP", "PENDENTE", destino, tentativas, Instant.now().minusSeconds(1),
                Instant.now());
    }

    Map<String, Object> linha(UUID id) {
        return su.jdbc().queryForMap("select * from notificacao where id = ?", id);
    }

    @Test
    void envioPeloCanalMarcaEnviada() {
        UUID id = pendente("+5511987654321", 0);

        envio.enviarPendentes();

        assertThat(canal.enviados).contains("+5511987654321|Mensagem " + id);
        assertThat(linha(id).get("status")).isEqualTo("ENVIADA");
        assertThat(linha(id).get("enviada_em")).isNotNull();
        assertThat(linha(id).get("proxima_tentativa")).isNull();
    }

    @Test
    void naoEnviaAntesDaHora() {
        UUID id = notificacao(alunoA, "WHATSAPP", "PENDENTE", "+5511900000001", 1,
                Instant.now().plus(1, ChronoUnit.HOURS), Instant.now());
        envio.enviarPendentes();
        assertThat(canal.enviados).noneMatch(e -> e.endsWith(id.toString()));
        assertThat(linha(id).get("status")).isEqualTo("PENDENTE");
    }

    @Test
    void falhaTemporariaReagendaComBackoff() {
        UUID id = pendente("+5511900000002", 0);
        canal.falha = new FalhaDeEnvio("503 indisponível", false);
        Instant antes = Instant.now();

        envio.enviarPendentes();

        var l = linha(id);
        assertThat(l.get("status")).isEqualTo("PENDENTE");
        assertThat(l.get("tentativas")).isEqualTo(1);
        assertThat(l.get("ultimo_erro")).isEqualTo("503 indisponível");
        Instant proxima = ((Timestamp) l.get("proxima_tentativa")).toInstant();
        assertThat(proxima).isBetween(antes.plusSeconds(50), Instant.now().plusSeconds(70));
    }

    @Test
    void erroInesperadoNoCanalNaoDesfazOsJaEnviados() {
        UUID bom = pendente("+5511900000010", 0);
        UUID ruim = pendente("+5511900000011", 0);
        canal.falha = new IllegalStateException("conversor quebrado");
        canal.falharSoPara = "+5511900000011";

        envio.enviarPendentes();

        assertThat(linha(bom).get("status")).isEqualTo("ENVIADA");
        assertThat(linha(ruim).get("status")).isEqualTo("PENDENTE");
        assertThat(linha(ruim).get("tentativas")).isEqualTo(1);
    }

    @Test
    void falhaDefinitivaEQuintaFalhaViramFalhou() {
        UUID definitiva = pendente("+5511900000003", 0);
        UUID quinta = pendente("+5511900000004", 4);
        canal.falha = new FalhaDeEnvio("400 número inexistente", true);
        envio.enviarPendentes();
        assertThat(linha(definitiva).get("status")).isEqualTo("FALHOU");

        canal.falha = new FalhaDeEnvio("503", false);
        su.jdbc().update("update notificacao set status = 'PENDENTE', proxima_tentativa = now(), tentativas = 4 "
                + "where id = ?", quinta);
        envio.enviarPendentes();
        assertThat(linha(quinta).get("status")).isEqualTo("FALHOU");
        assertThat(linha(quinta).get("tentativas")).isEqualTo(5);
    }

    @Test
    void reenviarSoDeFalhouEAuditado() {
        UUID falhou = notificacao(alunoA, "WHATSAPP", "FALHOU", "+5511900000005", 5, null, Instant.now());

        var r = ctx.post("/api/v1/notificacoes/" + falhou + "/reenviar", Map.of());
        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.texto("status")).isEqualTo("PENDENTE");
        assertThat(linha(falhou).get("tentativas")).isEqualTo(0);
        assertThat(su.jdbc().queryForObject("select count(*) from auditoria where acao = 'NOTIFICACAO_REENVIADA' "
                + "and entidade_id = ?", Integer.class, falhou)).isEqualTo(1);

        var de_novo = ctx.post("/api/v1/notificacoes/" + falhou + "/reenviar", Map.of());
        assertThat(de_novo.status()).isEqualTo(409);
        assertThat(de_novo.texto("codigo")).isEqualTo("NOTIFICACAO_NAO_FALHOU");
    }

    @Test
    void listaAdminComNomeEDestinoMascarado() {
        notificacao(alunoA, "WHATSAPP", "FALHOU", "+5511987654321", 5, null, Instant.now());
        notificacao(alunoB, "IN_APP", "ENVIADA", null, 0, null, Instant.now().minusSeconds(60));

        var r = ctx.get("/api/v1/notificacoes?status=FALHOU");

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.corpo().get("total").asLong()).isEqualTo(1);
        var item = r.corpo().get("itens").get(0);
        assertThat(item.get("alunoNome").asString()).isEqualTo("Ana Lima");
        assertThat(item.get("destino").asString()).isEqualTo("+55 11 •••••-4321");
        assertThat(item.get("canal").asString()).isEqualTo("WHATSAPP");
        assertThat(item.get("ultimoErro").asString()).isEqualTo("400");
        assertThat(ctx.get("/api/v1/notificacoes").corpo().get("total").asLong()).isEqualTo(2);
    }

    @Test
    void avisosSoDoAlunoEMarcarLidos() {
        notificacao(alunoA, "IN_APP", "ENVIADA", null, 0, null, Instant.now().minusSeconds(120));
        UUID recente = notificacao(alunoA, "IN_APP", "ENVIADA", null, 0, null, Instant.now());
        notificacao(alunoA, "WHATSAPP", "ENVIADA", "+5511987654321", 0, null, Instant.now());
        notificacao(alunoB, "IN_APP", "ENVIADA", null, 0, null, Instant.now());

        var r = portalA.get("/api/v1/eu/avisos");
        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.corpo().get("total").asLong()).isEqualTo(2);
        assertThat(r.corpo().get("naoLidos").asLong()).isEqualTo(2);
        assertThat(r.corpo().get("itens").get(0).get("id").asString()).isEqualTo(recente.toString());
        assertThat(r.corpo().get("itens").get(0).get("lida").asBoolean()).isFalse();

        assertThat(portalA.post("/api/v1/eu/avisos/lidos", Map.of()).texto("marcados")).isEqualTo("2");
        var depois = portalA.get("/api/v1/eu/avisos");
        assertThat(depois.corpo().get("naoLidos").asLong()).isZero();
        assertThat(depois.corpo().get("itens").get(0).get("lida").asBoolean()).isTrue();
    }

    @Test
    void outraAcademiaNaoVeNemReenvia() {
        UUID falhou = notificacao(alunoA, "WHATSAPP", "FALHOU", "+5511900000006", 5, null, Instant.now());
        var outro = comoAdmin(http, novoAdministrador(http));
        assertThat(outro.get("/api/v1/notificacoes").corpo().get("total").asLong()).isZero();
        assertThat(outro.post("/api/v1/notificacoes/" + falhou + "/reenviar", Map.of()).status()).isEqualTo(404);
    }

    @Test
    void academiaLigaEnvioPorWhatsapp() {
        Map<String, Object> dados = new HashMap<>(dadosAcademia("Academia Avisos"));
        dados.put("notificacoesWhatsapp", true);

        var r = ctx.put("/api/v1/academia", dados);

        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(200);
        assertThat(r.corpo().get("notificacoesWhatsapp").asBoolean()).isTrue();
        assertThat(ctx.get("/api/v1/academia").corpo().get("notificacoesWhatsapp").asBoolean()).isTrue();
        assertThat(su.jdbc().queryForObject("select count(*) from auditoria where acao = "
                + "'NOTIFICACOES_WHATSAPP_ALTERADAS' and academia_id = ?", Integer.class, admin.academiaId()))
                .isEqualTo(1);
        dados.remove("notificacoesWhatsapp");
        assertThat(ctx.put("/api/v1/academia", dados).corpo().get("notificacoesWhatsapp").asBoolean()).isTrue();
    }
}
