/**
 * Avisos aos alunos: consome os eventos de domínio do Kafka (primeiro consumidor real do projeto), grava um aviso
 * por evento e canal (idempotente) e envia os externos com retentativa pela porta {@code CanalNotificacao}.
 */
package com.locgym.notificacao;
