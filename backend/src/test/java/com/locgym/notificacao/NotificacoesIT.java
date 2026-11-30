package com.locgym.notificacao;

import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.TestcontainersConfig;
import com.locgym.TestcontainersConfig.BancoSuperusuario;
import com.locgym.apoio.Esperar;
import com.locgym.compartilhado.tenancy.DadosDeTeste;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Eventos publicados no Kafka real viram avisos; o consumidor é idempotente por evento e canal. */
@SpringBootTest(properties = {"locgym.outbox.relay-habilitado=false", "locgym.rotina-diaria.habilitada=false",
        "locgym.notificacao.envio-habilitado=false"})
@Import(TestcontainersConfig.class)
class NotificacoesIT {

    static final Duration LIMITE = Duration.ofSeconds(30);

    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired JsonMapper json;
    @Autowired BancoSuperusuario su;

    UUID academia;
    UUID aluno;

    @BeforeEach
    void preparar() {
        academia = DadosDeTeste.academia(su.jdbc());
        aluno = DadosDeTeste.aluno(su.jdbc(), DadosDeTeste.usuario(su.jdbc(), "notif-" + UUID.randomUUID() + "@teste.com"),
                academia, "ATIVO");
        su.jdbc().update("update aluno set nome = 'Ana Lima' where id = ?", aluno);
    }

    UUID enviar(String topico, UUID acad, Map<String, Object> dados) {
        UUID eventoId = UUID.randomUUID();
        enviarComId(topico, eventoId, acad, dados);
        return eventoId;
    }

    void enviarComId(String topico, UUID eventoId, UUID acad, Map<String, Object> dados) {
        String envelope = json.writeValueAsString(Map.of("evento_id", eventoId.toString(), "tipo", topico,
                "academia_id", acad.toString(), "ocorrido_em", Instant.now().toString(), "versao", 1, "dados", dados));
        enviarTexto(topico, acad, envelope);
    }

    void enviarTexto(String topico, UUID acad, String valor) {
        try {
            kafka.send(topico, acad.toString(), valor).get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    Map<String, Object> cobranca(UUID alunoId) {
        return Map.of("cobrancaId", UUID.randomUUID().toString(), "matriculaId", UUID.randomUUID().toString(),
                "alunoId", alunoId.toString(), "valor", 180.00, "vencimento", "2026-12-05");
    }

    Map<String, Object> checkin(UUID alunoId) {
        return Map.of("checkinId", UUID.randomUUID().toString(), "alunoId", alunoId.toString(), "data", "2026-11-23",
                "hora", "19:05:00", "origem", "QR");
    }

    List<Map<String, Object>> notificacoes(UUID eventoId) {
        return su.jdbc().queryForList("select * from notificacao where evento_id = ? order by canal", eventoId);
    }

    /** Evento posterior na mesma partição (mesma chave e tópico): quando ele chega, os anteriores já passaram. */
    void esperarSentinela(String topico, UUID acad, UUID alunoId) {
        Map<String, Object> dados = topico.startsWith("checkin") ? checkin(alunoId) : cobranca(alunoId);
        UUID sentinela = enviar(topico, acad, dados);
        Esperar.ate(() -> !notificacoes(sentinela).isEmpty(), LIMITE, "sentinela " + sentinela);
    }

    @Test
    void cobrancaGeradaViraAvisoInApp() {
        UUID evento = enviar("pagamento.gerado", academia, cobranca(aluno));

        Esperar.ate(() -> !notificacoes(evento).isEmpty(), LIMITE, "aviso da cobrança");
        var linhas = notificacoes(evento);
        assertThat(linhas).hasSize(1);
        var n = linhas.getFirst();
        assertThat(n.get("canal")).isEqualTo("IN_APP");
        assertThat(n.get("status")).isEqualTo("ENVIADA");
        assertThat(n.get("tipo")).isEqualTo("COBRANCA_GERADA");
        assertThat(n.get("aluno_id")).isEqualTo(aluno);
        assertThat(n.get("academia_id")).isEqualTo(academia);
        assertThat(n.get("mensagem")).isEqualTo("Olá, Ana! Sua mensalidade de R$ 180,00 vence em 05/12.");
    }

    @Test
    void reentregaNaoDuplica() {
        UUID evento = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            enviarComId("pagamento.atrasado", evento, academia, cobranca(aluno));
        }
        esperarSentinela("pagamento.atrasado", academia, aluno);
        assertThat(notificacoes(evento)).hasSize(1);
    }

    @Test
    void whatsappLigadoCriaPendenteComTelefoneE164() {
        su.jdbc().update("update academia set notificacoes_whatsapp = true where id = ?", academia);
        UUID evento = enviar("pagamento.atrasado", academia, cobranca(aluno));

        Esperar.ate(() -> notificacoes(evento).size() == 2, LIMITE, "dois canais");
        var whatsapp = notificacoes(evento).get(1);
        assertThat(whatsapp.get("canal")).isEqualTo("WHATSAPP");
        assertThat(whatsapp.get("status")).isEqualTo("PENDENTE");
        assertThat(whatsapp.get("destino")).isEqualTo("+5511988887777");
        assertThat(whatsapp.get("proxima_tentativa")).isNotNull();
    }

    @Test
    void avisoSoInternoNaoVaiPorWhatsapp() {
        su.jdbc().update("update academia set notificacoes_whatsapp = true where id = ?", academia);
        UUID evento = enviar("checkin.registrado", academia, checkin(aluno));

        Esperar.ate(() -> !notificacoes(evento).isEmpty(), LIMITE, "check-in");
        esperarSentinela("checkin.registrado", academia, aluno);
        assertThat(notificacoes(evento)).extracting(m -> m.get("canal")).containsExactly("IN_APP");
        assertThat(notificacoes(evento).getFirst().get("mensagem"))
                .isEqualTo("Presença registrada em 23/11 às 19:05. Bom treino, Ana!");
    }

    @Test
    void telefoneInvalidoDescarta() {
        su.jdbc().update("update academia set notificacoes_whatsapp = true where id = ?", academia);
        su.jdbc().update("update aluno set telefone = '123' where id = ?", aluno);
        UUID evento = enviar("matricula.vencida", academia, Map.of("matriculaId", UUID.randomUUID().toString(),
                "alunoId", aluno.toString(), "vigenteAte", "2026-11-10"));

        Esperar.ate(() -> notificacoes(evento).size() == 2, LIMITE, "dois canais");
        var whatsapp = notificacoes(evento).get(1);
        assertThat(whatsapp.get("status")).isEqualTo("DESCARTADA");
        assertThat((String) whatsapp.get("ultimo_erro")).contains("Telefone");
    }

    @Test
    void eventoDeAlunoDeOutraAcademiaIgnorado() {
        UUID outra = DadosDeTeste.academia(su.jdbc());
        UUID evento = enviar("pagamento.gerado", outra, cobranca(aluno));
        esperarSentinela("pagamento.gerado", outra, DadosDeTeste.aluno(su.jdbc(),
                DadosDeTeste.usuario(su.jdbc(), "notif-" + UUID.randomUUID() + "@teste.com"), outra, "ATIVO"));
        assertThat(notificacoes(evento)).isEmpty();
    }

    @Test
    void eventoSemOsCamposEsperadosEDescartadoSemRetentar() {
        long inicio = System.nanoTime();
        UUID incompleto = enviar("pagamento.gerado", academia, Map.of("alunoId", aluno.toString()));
        esperarSentinela("pagamento.gerado", academia, aluno);
        assertThat(notificacoes(incompleto)).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(8));
    }

    @Test
    void mensagemMalformadaNaoTravaOConsumidor() {
        enviarTexto("pagamento.gerado", academia, "isto não é json");
        enviarTexto("pagamento.gerado", academia, "{\"tipo\": \"pagamento.gerado\"}");
        UUID evento = enviar("pagamento.gerado", academia, cobranca(aluno));
        Esperar.ate(() -> !notificacoes(evento).isEmpty(), LIMITE, "evento depois das malformadas");
    }
}
