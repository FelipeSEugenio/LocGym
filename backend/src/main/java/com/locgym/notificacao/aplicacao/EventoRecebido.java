package com.locgym.notificacao.aplicacao;

import java.util.Map;
import java.util.UUID;

/** Envelope de um evento de domínio lido do Kafka; {@code dados} com os valores como texto. */
public record EventoRecebido(UUID eventoId, String tipo, UUID academiaId, Map<String, String> dados) {}
