package com.locgym.notificacao.infraestrutura;

import com.locgym.compartilhado.tenancy.ContextoTenant;
import com.locgym.compartilhado.tenancy.TenantContext;
import com.locgym.notificacao.aplicacao.EventoRecebido;
import com.locgym.notificacao.aplicacao.ServicoNotificacoes;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consumidor do grupo {@code locgym-notificacao}. O offset só avança depois que o aviso foi gravado (ack por
 * registro); reentregas são inofensivas (índice único por evento e canal). Mensagem malformada é registrada e
 * descartada, para não travar a partição.
 */
@Component
class ConsumidorEventos {

    static final String GRUPO = "locgym-notificacao";

    private static final Logger log = LoggerFactory.getLogger(ConsumidorEventos.class);

    private final ServicoNotificacoes servico;
    private final JsonMapper json;

    ConsumidorEventos(ServicoNotificacoes servico, JsonMapper json) {
        this.servico = servico;
        this.json = json;
    }

    @KafkaListener(id = GRUPO, groupId = GRUPO,
            topics = {"pagamento.gerado", "pagamento.atrasado", "pagamento.registrado", "matricula.vencida",
                    "matricula.renovada", "checkin.registrado"},
            autoStartup = "${locgym.notificacao.consumidor-habilitado:true}")
    void receber(ConsumerRecord<String, String> registro) {
        EventoRecebido evento = ler(registro);
        if (evento == null) {
            return;
        }
        TenantContext.definir(ContextoTenant.sistema(evento.academiaId()));
        try {
            servico.registrar(evento);
        } catch (IllegalArgumentException e) {
            log.error("Evento {} ({}) descartado: {}", evento.eventoId(), evento.tipo(), e.getMessage());
        } finally {
            TenantContext.limpar();
        }
    }

    private EventoRecebido ler(ConsumerRecord<String, String> registro) {
        try {
            JsonNode raiz = json.readTree(registro.value());
            JsonNode dados = raiz.get("dados");
            if (!raiz.hasNonNull("evento_id") || !raiz.hasNonNull("academia_id") || dados == null || !dados.isObject()) {
                throw new IllegalArgumentException("envelope incompleto");
            }
            Map<String, String> valores = new LinkedHashMap<>();
            dados.properties().forEach(e -> {
                if (!e.getValue().isNull()) {
                    valores.put(e.getKey(), e.getValue().isValueNode() ? e.getValue().asString() : e.getValue().toString());
                }
            });
            return new EventoRecebido(UUID.fromString(raiz.get("evento_id").asString()), registro.topic(),
                    UUID.fromString(raiz.get("academia_id").asString()), valores);
        } catch (JacksonException | IllegalArgumentException e) {
            log.error("Mensagem descartada em {}-{}@{}: {}", registro.topic(), registro.partition(), registro.offset(),
                    e.getMessage());
            return null;
        }
    }
}
