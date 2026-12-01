# LocGym — Fase 6 (Evolução) — Design

Data: 2026-11-30
Status: decidido pelo executor (o usuário autorizou em 2026-11-30 a execução autônoma das Fases 5 e 6, com um relatório final das escolhas). Todas as decisões abaixo são **revisáveis** pelo usuário.
Base: [design geral](design.md) (§5.6 módulo `notificacao` e porta `CanalNotificacao`), [roadmap](../08-roadmap.md) (Fase 6), designs das fases [3](fase-3-design.md), [4](fase-4-design.md) e [5](fase-5-design.md), [especificação](especificacao.md) (§15 notificações, §22 Fase 6).

## 1. Intenção

O roadmap reserva para a Fase 6:
- notificações e WhatsApp;
- gateway de pagamento;
- relatórios avançados;
- app mobile;
- demo pública online (deploy, HTTPS, Kafka gerenciado, reset dos dados de demo).

O MVP (Fases 1–5) está completo. Esta fase transforma essas promessas em funcionalidades **demonstráveis localmente**, sem depender de contas pagas nem de serviços de terceiros que o executor não pode contratar.

O principal valor técnico para o portfólio está no Kafka. Até aqui os eventos são publicados, mas **ninguém os consome**. A Fase 6 cria o primeiro consumidor real (notificações), com idempotência por `evento_id`, retentativas e um adaptador de WhatsApp pronto para credenciais reais.

## 2. Objetivos, não-objetivos, anti-objetivos

**Objetivos**
1. **Notificações:**
   - módulo `notificacao` que consome os eventos do Kafka e grava avisos por aluno;
   - envio por canal: `IN_APP` (aba "Avisos" no portal) e `WHATSAPP` (adaptador da WhatsApp Cloud API, desligado sem credenciais; no lugar dele, o canal `LOG`);
   - tela de notificações no painel admin, com reenvio das que falharam.
2. **Pagamento online:**
   - porta `GatewayPagamento` com um **provedor simulado** que gera PIX "copia e cola" no padrão BR Code (EMV, com CRC16);
   - webhook assinado (HMAC) e idempotente que registra o pagamento pelo fluxo existente;
   - botão "Pagar com PIX" no portal do aluno.
3. **Relatórios avançados:**
   - exportação CSV (frequência e recebimentos);
   - relatório de **risco de evasão** (alunos ativos sem treinar há N dias);
   - **evolução mensal** dos últimos 12 meses.
4. **App mobile como PWA:** instalável, com ícones, tema, service worker para o app shell e aviso de nova versão.
5. **Preparação para demo pública:**
   - `docker-compose.prod.yml` com HTTPS automático (Caddy);
   - configuração de Kafka gerenciado (SASL/SSL por variáveis);
   - **reset diário dos dados de demonstração**;
   - guia de deploy.

   O deploy em si fica para o usuário.

**Não-objetivos**
- Contratar ou configurar serviços reais: conta Meta/WhatsApp Business, gateway (Mercado Pago, Asaas, etc.), domínio, hospedagem e Kafka gerenciado. O executor não pode criar contas nem gerar custos. Os adaptadores e o guia deixam isso a uma configuração de distância.
- App nativo (Android/iOS) ou Capacitor. A PWA cobre o uso no celular sem loja de apps.
- E-mail, SMS e push notifications do navegador.
- Preferências de notificação por aluno. Fica uma chave por academia.
- Cartão de crédito, boleto, estorno e conciliação bancária.

**Anti-objetivos**
- **Notificação duplicada** quando o Kafka reentrega um evento (at-least-once): o consumidor tem de ser idempotente.
- **Pagamento registrado duas vezes** quando o webhook chega repetido, ou registrado em outra academia.
- Webhook aceito **sem assinatura válida**.
- Dados pessoais no Kafka. Os eventos continuam só com ids, e o consumidor busca nome e telefone no banco, sob RLS.
- O service worker servir **dados da API em cache** (cobranças ou QR vencidos). Só o app shell vai para o cache.
- O reset da demo apagar **qualquer coisa fora das academias de demonstração**.
- Configuração de produção subir com segredos vazios.

## 3. Abordagens consideradas

| Tema | Opções | Decisão |
|---|---|---|
| Notificações | **A) Consumidor Kafka (`@KafkaListener`), grupo `locgym-notificacao`**; B) listener de eventos em memória (Spring Modulith) | **A**: é o que justifica o Kafka no projeto. Desacopla e sobrevive a reinícios, porque o offset só avança depois de gravar. B não exercita o broker. |
| Idempotência | **Índice único `(evento_id, canal)` + `insert … on conflict do nothing`**; tabela de eventos processados | Índice na própria tabela: uma linha por evento e canal, sem tabela extra. |
| WhatsApp | **WhatsApp Cloud API (oficial da Meta), via `RestClient`**; Twilio; biblioteca não oficial | Cloud API: oficial, HTTP simples, mensagens de template. Testado contra um servidor HTTP falso (MockRestServiceServer). Sem `WHATSAPP_TOKEN`, o canal efetivo é `LOG`. |
| Gateway | **Provedor simulado atrás da porta `GatewayPagamento`**; sandbox de um provedor real | Simulado: sandbox exige conta. A porta + o webhook assinado + a idempotência são a parte que importa e ficam iguais para um provedor real. |
| Webhook sem contexto de tenant | **Função `SECURITY DEFINER` que acha a academia pelo `id_externo`** (precedente: ADR-013); webhook com academia na URL | Função: a URL não precisa expor a academia e o RLS continua valendo no resto do fluxo. |
| App mobile | **PWA com `@angular/service-worker`**; Capacitor; nativo | PWA: zero código novo de UI, instalável, mesma base de testes. |
| Demo online | **Preparar (compose de produção, Caddy, reset, guia) sem publicar**; publicar em algum provedor | Preparar: publicar exige conta, domínio e custo, decisão do usuário. |

## 4. Módulos e dependências

- **`notificacao` (novo):**
  - **domínio:** `Notificacao`, `TipoNotificacao`, `Canal`, `StatusNotificacao`, `Mensagens` (templates);
  - **aplicação:** `ServicoNotificacoes` (registrar a partir do evento, enviar pendentes, reenviar, listar) e as portas `CanalNotificacao` e `ConsultaDestinatarios`;
  - **infraestrutura:** consumidor Kafka, `CanalLog`, `CanalWhatsApp`, repositório JDBC/JPA e agendador de envio (ShedLock);
  - **web:** `/api/v1/notificacoes` (admin) e `/api/v1/eu/avisos` (aluno);
  - **depende de:** `aluno` (`Alunos`: nome e telefone), `academia` (academias ativas e chave de notificações) e `compartilhado`.
- **`pagamento`:**
  - porta `GatewayPagamento`;
  - adaptador `GatewayPagamentoSimulado`;
  - tabela `pagamento_online`;
  - endpoints PIX do aluno, webhook e simulador (perfis `dev`/`demo`).
- **`relatorio`:** novas consultas (evasão, mensal) e exportação CSV.
- **`demo`:** reset agendado (perfil `demo` + `locgym.demo.reset-cron`).
- **Frontend:**
  - aba "Avisos" e "Pagar com PIX" no portal;
  - telas "Notificações" e "Evasão"/"Mensal"/CSV no admin;
  - PWA.

## 5. Modelo de dados (migrations V9 e V10)

**V9 — notificações**

```
notificacao (tenant, RLS FORCE)
  id uuid pk, academia_id, aluno_id → aluno, evento_id uuid not null, tipo varchar(30), canal varchar(10)
  (IN_APP | WHATSAPP | LOG), destino varchar(20) null (telefone E.164 no WhatsApp), mensagem varchar(500),
  status varchar(10) (PENDENTE | ENVIADA | FALHOU | DESCARTADA), tentativas int, proxima_tentativa timestamptz,
  ultimo_erro varchar(300), lida_em timestamptz null (IN_APP), criada_em, enviada_em
  unique (evento_id, canal)
  index (academia_id, status, proxima_tentativa), index (academia_id, aluno_id, criada_em desc)
academia.notificacoes_whatsapp boolean not null default false
```

**V10 — pagamento online**

```
pagamento_online (tenant, RLS FORCE)
  id uuid pk, academia_id, cobranca_id → pagamento, provedor varchar(20), id_externo varchar(64) unique,
  copia_e_cola varchar(512), valor numeric(10,2), status varchar(10) (CRIADO | PAGO | EXPIRADO),
  expira_em timestamptz, criado_em, pago_em
  index (academia_id, cobranca_id)
função security definer academia_do_pagamento_online(p_id_externo text) returns uuid
  (só devolve academia_id; execute concedido a locgym_app)
```

## 6. Regras

### 6.1 Quais eventos viram notificação

| Evento | Tipo | Mensagem (resumo) | Canais |
|---|---|---|---|
| `pagamento.gerado` | `COBRANCA_GERADA` | "Sua mensalidade de R$ X vence em dd/mm." | IN_APP + WHATSAPP |
| `pagamento.atrasado` | `COBRANCA_ATRASADA` | "Sua mensalidade de R$ X venceu em dd/mm. Regularize na recepção para continuar treinando." | IN_APP + WHATSAPP |
| `pagamento.registrado` | `PAGAMENTO_CONFIRMADO` | "Recebemos seu pagamento de R$ X. Obrigado!" | IN_APP |
| `matricula.vencida` | `MATRICULA_VENCIDA` | "Sua matrícula venceu em dd/mm por falta de pagamento." | IN_APP + WHATSAPP |
| `matricula.renovada` | `MATRICULA_RENOVADA` | "Matrícula renovada até dd/mm." | IN_APP |
| `checkin.registrado` | `CHECKIN_CONFIRMADO` | "Presença registrada em dd/mm às HH:mm (Gi 19:00)." | IN_APP |

Regras gerais:
- Os outros eventos são ignorados (o offset avança).
- O texto é montado na hora do consumo, com o nome do aluno buscado no banco. Os eventos não trazem dados pessoais.
- Um evento de aluno que não existe mais na academia é ignorado.

### 6.2 Canal externo

- **WHATSAPP:** só quando a academia ligou `notificacoes_whatsapp` e o aluno tem telefone que normaliza para E.164 brasileiro (`+55` + DDD + 8 ou 9 dígitos).
  - Telefone inválido: a linha nasce `DESCARTADA`, com o motivo.
  - Envio pela Cloud API com mensagem de template (nome configurável: `locgym_aviso`, com o texto como parâmetro).
  - Sem credenciais configuradas, o canal efetivo é `LOG`: grava "enviada" com o destino mascarado e escreve no log.
- **IN_APP:** nasce `ENVIADA`; `lida_em` é preenchido quando o aluno abre os avisos.

### 6.3 Envio e retentativa

- Agendador a cada 30 s (ShedLock), academia por academia, no contexto `sistema` (como a rotina diária).
- Pega as `PENDENTE` com `proxima_tentativa ≤ agora`, até 50 por academia.
- Falha: `tentativas++` e próxima tentativa em 1 min, 5 min, 30 min e 2 h. Na 5ª falha, `FALHOU`.
- O admin pode **reenviar** uma `FALHOU`: volta a `PENDENTE`, com `tentativas = 0`, e a ação é auditada.
- Erro 4xx do WhatsApp (número inexistente, template inválido) vira `FALHOU` direto, sem retentativa.

### 6.4 Pagamento online (PIX simulado)

- **Gerar o PIX:** o aluno, no portal, pode gerar PIX apenas para a **cobrança em aberto mais antiga** das suas matrículas (a quitação é em ordem: regra existente).
  - Se já existe um PIX `CRIADO` não expirado para a cobrança, devolve o mesmo.
  - O PIX expira em 30 min.
  - Cobrança de outro aluno: 404. Cobrança fechada: 409 `COBRANCA_NAO_ABERTA`. Fora de ordem: 409 `COBRANCA_FORA_DE_ORDEM`.
- **BR Code:** EMV MPM com:
  - chave = CNPJ da academia;
  - nome e cidade da academia (sem acento, truncados);
  - valor;
  - txid = `id_externo` (25 caracteres alfanuméricos);
  - CRC16-CCITT (0xFFFF).
- **Webhook:** `POST /api/v1/webhooks/pagamentos/simulado`, público (sem JWT), cabeçalho `X-Assinatura: sha256=<hex HMAC do corpo>` com `GATEWAY_SEGREDO_WEBHOOK`.
  - Assinatura inválida ou ausente: 401.
  - `id_externo` desconhecido: 404.
  - Já pago: 200, sem efeito (idempotente).
  - Pago: marca `PAGO` e registra o pagamento da cobrança pelo `ServicoCobrancas` (forma PIX, data de negócio do `pagoEm`), na academia encontrada pela função `SECURITY DEFINER`. Tudo na mesma transação.
  - Se a cobrança já foi quitada por outro meio, o PIX vira `PAGO` mesmo assim; o valor fica registrado em `pagamento_online`, e a duplicidade é visível ao admin.
  - O webhook nunca falha com 5xx para o provedor por regra de negócio: responde 200 com `{"resultado": "COBRANCA_JA_QUITADA"}`.
- **Simulador** (perfis `dev` e `demo`): `POST /api/v1/eu/pix/{idExterno}/simular-pagamento` (perfil ALUNO), que assina e entrega ao mesmo processamento do webhook. Serve para a demo mostrar o ciclo completo.

### 6.5 Relatórios avançados

- **Evasão** (`GET /api/v1/relatorios/evasao?dias=14`, 1–180):
  - alunos ATIVOS com matrícula ATIVA cujo último check-in ATIVO foi há ≥ `dias` dias, ou que nunca treinaram com matrícula iniciada há ≥ `dias` dias;
  - colunas: aluno, telefone, plano, último check-in (ou nulo) e dias sem treinar;
  - ordenado pelos mais dias.
- **Mensal** (`GET /api/v1/relatorios/mensal`): os últimos 12 meses, incluindo o corrente, cada um com:
  - recebidos (qtd e valor);
  - check-ins ATIVOS;
  - novas matrículas (`data_inicio` no mês, qualquer status);
  - cancelamentos (`matricula.status = CANCELADA` com `atualizado_em` no mês).

  Meses sem dados vêm com zero.
- **CSV:**
  - `GET /api/v1/relatorios/frequencia.csv?agrupar&de&ate` (todas as linhas, sem paginação);
  - `GET /api/v1/relatorios/recebimentos.csv?de&ate` (uma linha por cobrança paga: data, aluno, valor, forma).

  Formato:
  - UTF-8 com BOM;
  - separador `;`;
  - números com vírgula e datas `dd/MM/yyyy`;
  - `Content-Disposition: attachment; filename=…`.

  Assim o arquivo abre direto no Excel em pt-BR. Textos com `;`, aspas ou quebra de linha vão entre aspas. Textos que começam com `=`, `+`, `-` ou `@` ganham um apóstrofo na frente, contra injeção de fórmula.

### 6.6 PWA

- `@angular/service-worker` (ngsw), com `manifest.webmanifest`:
  - nome "LocGym", `short_name` "LocGym";
  - `start_url` "/", `display` "standalone";
  - tema na cor primária;
  - ícones 192 e 512, também maskable.
- Cache **só do app shell** (index, JS, CSS, fontes, ícones). `dataGroups` vazio: nada de `/api` em cache.
- Aviso "Nova versão disponível — atualizar" via `SwUpdate`.
- O service worker só é registrado no build de produção e fora de `localhost:4200` em desenvolvimento.

### 6.7 Preparação para produção e demo pública

- **`docker-compose.prod.yml`** (sobreposição):
  - serviço `caddy` com HTTPS automático para `DOMINIO`, fazendo proxy para o frontend;
  - Postgres e Kafka sem portas expostas;
  - perfil `prod`.
- **Perfil `prod`** falha na subida se faltar `JWT_CHAVE_PRIVADA`, `CHECKIN_CHAVE_QR` ou `GATEWAY_SEGREDO_WEBHOOK`, ou se `DB_APP_PASSWORD` for o valor padrão.
- **Kafka gerenciado:** `KAFKA_SECURITY_PROTOCOL`, `KAFKA_SASL_MECHANISM` e `KAFKA_SASL_JAAS_CONFIG` vão para `spring.kafka.properties`. Os padrões continuam os locais.
- **Reset da demo** (perfil `demo` + `locgym.demo.reset-cron`, padrão desligado; no compose de produção, `0 0 4 * * *` em São Paulo):
  - apaga os dados das duas academias de demonstração (ids fixos), em ordem de FK, academia por academia, sob RLS;
  - apaga os usuários sem nenhum vínculo restante que foram criados nessas academias;
  - recarrega o script.

  Antes de apagar, confere que o id é um dos dois fixos. ShedLock garante uma execução por vez.
- **Guia:** `docs/10-deploy.md` (VPS com Docker, DNS, `.env` de produção, Kafka gerenciado, reset, backups).

## 7. API nova (resumo)

| Método e rota | Perfil | Descrição |
|---|---|---|
| `GET /api/v1/eu/avisos?pagina&tamanho` | ALUNO | Avisos IN_APP do aluno, mais recentes primeiro, com `naoLidos` |
| `POST /api/v1/eu/avisos/lidos` | ALUNO | Marca todos como lidos |
| `GET /api/v1/notificacoes?status&tipo&pagina&tamanho` | ADMIN | Notificações da academia (todos os canais), com nome do aluno e destino mascarado |
| `POST /api/v1/notificacoes/{id}/reenviar` | ADMIN | `FALHOU` volta a `PENDENTE` (409 `NOTIFICACAO_NAO_FALHOU` caso contrário) |
| `PUT /api/v1/academia` | ADMIN | aceita `notificacoesWhatsapp` (nulo mantém) |
| `POST /api/v1/eu/cobrancas/{id}/pix` | ALUNO | `{idExterno, copiaECola, valor, expiraEm, simulavel}` |
| `POST /api/v1/eu/pix/{idExterno}/simular-pagamento` | ALUNO (dev/demo) | Simula a confirmação do provedor |
| `POST /api/v1/webhooks/pagamentos/simulado` | público, assinado | Confirmação do provedor |
| `GET /api/v1/relatorios/evasao?dias` | ADMIN | Risco de evasão |
| `GET /api/v1/relatorios/mensal` | ADMIN | 12 meses |
| `GET /api/v1/relatorios/frequencia.csv`, `/recebimentos.csv` | ADMIN | Exportação |

## 8. Eventos

- Nenhum tópico novo.
- O consumidor lê os tópicos existentes com o grupo `locgym-notificacao`.
- O offset só é confirmado depois de gravar (ack manual por registro); em erro inesperado, há retentativa e depois log de erro.
- Mensagem malformada é registrada e descartada; não trava a partição.
- O pagamento confirmado pelo webhook gera o `pagamento.registrado` de sempre.

## 9. Auditoria

- Novas ações: `NOTIFICACAO_REENVIADA` e `PAGAMENTO_ONLINE_CONFIRMADO`. O usuário do webhook fica nulo e o motivo é "webhook simulado".
- A chave `notificacoes_whatsapp` entra na auditoria de alteração da academia.

## 10. Testes

- **Unidade:**
  - `Mensagens` (textos e formatação pt-BR);
  - normalização de telefone E.164;
  - backoff;
  - BR Code (estrutura EMV e CRC16 conferidos contra um exemplo conhecido);
  - assinatura HMAC;
  - CSV (BOM, separador, aspas, injeção de fórmula).
- **Integração:**
  - `NotificacoesIT`: evento publicado no Kafka real (Testcontainers) vira notificação; reentrega do mesmo evento não duplica; WhatsApp desligado não cria linha WHATSAPP; ligado com telefone inválido cria DESCARTADA; envio pelo canal falso; retentativa e FALHOU; reenvio; avisos do aluno só dele; RLS.
  - `CanalWhatsAppTest` com `MockRestServiceServer`: corpo do template, cabeçalho Bearer, 4xx definitivo e 5xx com retentativa.
  - `PagamentoOnlineIT`:
    - gera PIX só da cobrança mais antiga e devolve o mesmo PIX na segunda chamada;
    - webhook com assinatura inválida → 401;
    - webhook válido quita a cobrança e ativa a matrícula PENDENTE;
    - webhook repetido não duplica;
    - `id_externo` de outra academia não vaza;
    - simulador só nos perfis dev/demo.
  - `RelatoriosAvancadosIT`: evasão, mensal e CSV.
  - `ResetDemoIT`: o reset apaga e recarrega as academias de demonstração sem tocar numa academia comum criada no mesmo banco.
- **Frontend:**
  - Avisos (badge de não lidos);
  - Pagar com PIX (copia e cola, copiar, simular);
  - Notificações admin (reenviar);
  - Evasão e Mensal;
  - botões de CSV;
  - aviso de nova versão da PWA.
- **E2E:** aluno paga com PIX simulado e a cobrança aparece paga; o admin vê o aviso na lista de notificações.

## 11. Documentação

- README:
  - destaques da Fase 6;
  - como ligar o WhatsApp;
  - PWA;
  - link para o guia de deploy.
- `docs/`:
  - 02: RF13 ✅ e novos RFs;
  - 04: tabelas novas;
  - 05: módulo `notificacao`;
  - 06: rotas;
  - 07: o consumidor;
  - 08: Fase 6 concluída e o que ficou para depois;
  - 09: ADR-027 a ADR-031.
- Novo guia `docs/10-deploy.md`.

## 12. Deixado para o construtor

- Nomes internos de classes e DTOs.
- Visual das telas.
- Textos exatos das mensagens, dentro do sentido da §6.1.
- Tamanho dos lotes.

## 13. Decisões do executor (todas revisáveis)

1. Consumidor Kafka real para notificações; idempotência por índice único `(evento_id, canal)`.
2. Canais `IN_APP` sempre, `WHATSAPP` por academia (padrão desligado), `LOG` quando faltam credenciais.
3. WhatsApp Cloud API oficial com mensagem de template; sem conta, nada é enviado de verdade.
4. Gateway simulado com BR Code válido e webhook assinado; a porta permite plugar um provedor real.
5. Webhook acha a academia por função `SECURITY DEFINER`, mesmo padrão do ADR-013.
6. App mobile como PWA, sem cache de API.
7. Demo pública **preparada, não publicada**: compose de produção com Caddy, perfil `prod` que exige segredos, Kafka gerenciado por variáveis, reset diário e guia de deploy.
8. Relatórios avançados escolhidos: evasão, mensal e CSV.
