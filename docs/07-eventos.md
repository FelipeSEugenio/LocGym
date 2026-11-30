# 07 — Eventos

## Como publicar

Um módulo publica um evento de domínio pela porta `PublicadorEventos`, **dentro da sua transação**:

```java
record CheckinRegistrado(UUID academiaId, UUID alunoId, Instant entradaEm) implements EventoDominio {
    public String tipo() { return "checkin.registrado"; }
    public int versao() { return 1; }
}

@Transactional
void registrar(...) {
    // ... grava o check-in ...
    publicador.publicar(new CheckinRegistrado(academiaId, alunoId, agora));
}
```

Chamar `publicar` fora de transação lança `IllegalTransactionStateException`.

## Transactional outbox

```mermaid
sequenceDiagram
    participant M as Módulo
    participant DB as PostgreSQL
    participant R as OutboxRelay (a cada 1 s)
    participant K as Kafka
    M->>DB: transação de negócio + INSERT outbox_evento
    Note over M,DB: commit — ou rollback e o evento some junto
    R->>DB: pg_try_advisory_xact_lock (um relay por vez)
    R->>DB: pendentes ORDER BY sequencia LIMIT 100
    loop cada evento, em ordem
        R->>K: send(tópico = tipo, chave = academia_id)
        alt sucesso
            R->>DB: publicado_em = agora
        else falha
            R->>DB: tentativas++, ultimo_erro — interrompe o lote
        end
    end
```

Garantias:
- **Atomicidade:** o evento existe se e somente se a transação de negócio foi confirmada.
- **Retry:** um evento com falha continua pendente e é tentado de novo no próximo ciclo; `tentativas` e `ultimo_erro` ficam registrados.
- **Ordem:** publicação em ordem de `sequencia`, interrompida na primeira falha (nenhum evento posterior passa à frente); um único relay ativo por vez (advisory lock); chave = `academia_id` mantém os eventos de cada academia — e de cada agregado dela — na mesma partição.
- **Entrega at-least-once:** consumidores devem ser idempotentes por `evento_id` (presente no envelope e no header Kafka `evento_id`).
- **Kafka indisponível** não derruba o backend: os eventos acumulam no outbox.

Configuração (`locgym.outbox.*`): `relay-habilitado` (true), `intervalo-ms` (1000), `lote` (100), `timeout-envio-ms` (5000).

## Envelope

```json
{
  "evento_id": "0b8f5c6e-6a51-4a39-9f0e-3c9d1f0a7a11",
  "tipo": "checkin.registrado",
  "academia_id": "5d0c2f7e-1d6b-4c43-8a8b-2a4c9b7e1f00",
  "ocorrido_em": "2026-11-21T21:40:00.123Z",
  "versao": 1,
  "dados": { "alunoId": "…", "entradaEm": "…" }
}
```

Chave da mensagem: `academia_id` (ou `evento_id`, se o evento não tiver academia).

**Formato do payload armazenado:** a coluna `outbox_evento.payload` é `jsonb`. O PostgreSQL guarda `jsonb` em forma binária normalizada: **espaços em branco são descartados e a ordem das chaves pode mudar** (chaves duplicadas também são reduzidas à última). Por isso a mensagem publicada no Kafka pode não ser byte a byte igual ao JSON serializado pela aplicação, embora seja semanticamente equivalente. Consumidores devem interpretar o envelope como JSON (por nome de campo) — nunca comparar a string bruta, depender da ordem das chaves ou calcular hash/assinatura sobre o texto da mensagem.

## Catálogo de tópicos

Os tópicos da Fase 3 são criados na subida (`NewTopic`, 3 partições) pelos módulos donos. `dados` traz só ids, valores e datas — **nunca CPF, e-mail ou nome**. A extensão da vigência após um pagamento **não** passa pelo Kafka: acontece na mesma transação (ver [05 — Arquitetura](05-arquitetura.md)).

| Tópico | Produtor | `dados` | Consumidores previstos | Fase |
|---|---|---|---|---|
| `matricula.criada` | matricula | matriculaId, alunoId, planoId, valor, dataInicio | notificacao, relatorio | ✅ 3 |
| `matricula.renovada` | matricula (a cada quitação após a primeira) | matriculaId, alunoId, vigenteAte | notificacao (aviso de renovação) | ✅ 3 |
| `matricula.vencida` | matricula (rotina diária) | matriculaId, alunoId, vigenteAte | notificacao | ✅ 3 |
| `matricula.suspensa` | matricula | matriculaId, alunoId, motivo | notificacao | ✅ 3 |
| `matricula.reativada` | matricula | matriculaId, alunoId, dias, vigenteAte | notificacao | ✅ 3 |
| `matricula.cancelada` | matricula | matriculaId, alunoId, motivo | notificacao, relatorio | ✅ 3 |
| `pagamento.gerado` | pagamento | cobrancaId, matriculaId, alunoId, valor, vencimento | notificacao (aviso de vencimento) | ✅ 3 |
| `pagamento.registrado` | pagamento | cobrancaId, matriculaId, alunoId, valor, dataPagamento, forma | notificacao, relatorio | ✅ 3 |
| `pagamento.atrasado` | pagamento (rotina diária, ou cobrança que já nasce vencida) | cobrancaId, matriculaId, alunoId, valor, vencimento | notificacao (atraso/inadimplência) | ✅ 3 |
| `pagamento.cancelado` | pagamento (abono ou cancelamento da matrícula) | cobrancaId, matriculaId, alunoId, valor, motivo | notificacao, relatorio | ✅ 3 |
| `checkin.registrado` | frequencia (QR e presença manual) | checkinId, alunoId, aulaId?, horarioId?, data, hora, origem, pontualidade? | notificacao (confirmação), relatorio | ✅ 4 |
| `checkin.corrigido` | frequencia | checkinAntigoId, checkinNovoId, alunoId, aulaId?, horarioId?, data, hora, origem, pontualidade? | relatorio | ✅ 4 |
| `checkin.excluido` | frequencia | checkinId, alunoId, motivo | relatorio | ✅ 4 |

## Consumidor: notificações (Fase 6)

O módulo `notificacao` é o primeiro consumidor real.

- **Grupo e tópicos:** grupo `locgym-notificacao`, que lê `pagamento.gerado`, `pagamento.atrasado`, `pagamento.registrado`, `matricula.vencida`, `matricula.renovada` e `checkin.registrado`.
- **Contexto:** cada mensagem é processada no contexto `sistema` da academia do envelope, sob RLS. Nome e telefone do aluno vêm do banco; o evento continua sem dados pessoais.
- **Idempotência:** `insert … on conflict (evento_id, canal) do nothing`. Reentregas (at-least-once) não duplicam avisos.
- **Offset:** confirmado por registro (`ack-mode: record`), só depois que o listener terminou. Um grupo novo lê desde o início (`earliest`), o que é seguro pela idempotência.
- **Erros:**
  - envelope malformado ou evento sem os campos esperados: registrado no log e descartado na hora, sem travar a partição;
  - erro inesperado (ex.: banco fora): 5 novas tentativas, com 2 s entre elas, e então log e próximo registro.
