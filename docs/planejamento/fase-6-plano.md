# Fase 6 (Evolução) — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** notificações consumidas do Kafka (in-app + WhatsApp), PIX simulado com webhook assinado, relatórios avançados (evasão, mensal, CSV), PWA e preparação para demo pública (compose de produção, Kafka gerenciado, reset da demo).

**Architecture:**
- Novo módulo `notificacao`: consumidor Kafka idempotente, envio agendado por academia sob RLS e porta `CanalNotificacao` com adaptadores LOG e WhatsApp Cloud API.
- `pagamento` ganha a porta `GatewayPagamento`, com adaptador simulado (BR Code EMV), webhook HMAC e função `SECURITY DEFINER` para achar a academia.
- `relatorio` ganha consultas novas e saída CSV.
- Frontend com telas novas e service worker.
- Infra: `docker-compose.prod.yml` com Caddy.

**Tech Stack:** Java 21, Spring Boot 4, Spring Kafka, Spring Modulith, PostgreSQL (RLS), Angular 22, `@angular/service-worker`, Playwright, Caddy.

**Spec:** `docs/planejamento/fase-6-design.md`

## Global Constraints

- Eventos continuam sem dados pessoais. O consumidor busca nome e telefone no banco, sob RLS, no contexto `ContextoTenant.sistema(academiaId)`.
- Idempotência: `unique (evento_id, canal)` em `notificacao`; `unique (id_externo)` em `pagamento_online`; webhook repetido → 200 sem efeito.
- Backoff de envio: 1 min, 5 min, 30 min, 2 h; 5ª falha → `FALHOU`; 4xx do WhatsApp → `FALHOU` direto.
- PIX: só a cobrança em aberto mais antiga; expira em 30 min; reaproveita o `CRIADO` não expirado.
- Webhook: `X-Assinatura: sha256=<hex HMAC-SHA256 do corpo>` com `GATEWAY_SEGREDO_WEBHOOK`. Comparação em tempo constante.
- CSV: UTF-8 com BOM, `;`, vírgula decimal, `dd/MM/yyyy`, proteção contra injeção de fórmula.
- Service worker sem `dataGroups` (nada de `/api` em cache).
- O reset da demo só toca as academias `00000000-0000-4000-8000-000000000001` e `…0002`.
- Commits Conventional Commits com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. Mesmo evento entregue duas vezes (inclusive em paralelo) → uma notificação por canal → `NotificacoesIT.reentregaNaoDuplica`.
2. Webhook com corpo alterado ou de outra academia → 401/404, nada pago → `PagamentoOnlineIT.webhookAssinaturaInvalida401`, `naoVazaEntreAcademias`.
3. Aluno sem telefone válido com WhatsApp ligado → `DESCARTADA` com motivo, sem exceção no consumidor → `NotificacoesIT.telefoneInvalidoDescarta`.
4. Reset da demo com uma academia comum no banco → a comum fica intacta → `ResetDemoIT.naoTocaAcademiaComum`.
5. Nome de aluno começando com `=` no CSV → sai com apóstrofo → `CsvTest.protegeInjecaoDeFormula`.

---

### Task 1: Domínio das notificações + migration V9

**Files:**
- Create: `backend/src/main/resources/db/migration/V9__notificacoes.sql`
- Create: `backend/src/main/java/com/locgym/notificacao/dominio/{Notificacao,TipoNotificacao,Canal,StatusNotificacao,Mensagens,Telefone,Backoff}.java`
- Test: `backend/src/test/java/com/locgym/notificacao/dominio/{MensagensTest,TelefoneTest,NotificacaoTest}.java`

**Interfaces:**
- `Telefone.e164(String bruto): Optional<String>`: retira tudo que não é dígito, remove um `55` inicial se o resto tiver 10–11 dígitos e exige DDD 11–99 e 10 ou 11 dígitos. Resultado `+55…`.
- `Mensagens.texto(TipoNotificacao tipo, String primeiroNome, Map<String,Object> dados): String`, com moeda `R$ 1.234,56` e datas `dd/MM`.
- `Notificacao.falhar(String erro, boolean definitivo, Instant agora)`: `tentativas++`, `proximaTentativa = agora + Backoff.apos(tentativas)`; `FALHOU` se `definitivo` ou `tentativas >= 5`.
- `Notificacao.enviada(Instant)`, `Notificacao.reenviar()` (só de `FALHOU`; senão `RegraVioladaException("NOTIFICACAO_NAO_FALHOU")`).
- `Backoff.apos(int tentativas): Duration` → 1 min, 5 min, 30 min, 2 h.

- [ ] Testes de unidade (RED), implementação, verde.
- [ ] Commit: `feat(notificacao): domínio, mensagens e migration`.

### Task 2: Consumidor Kafka e registro idempotente

**Files:**
- Create: `notificacao/aplicacao/ServicoNotificacoes.java` (`registrar(EventoRecebido)`), `notificacao/aplicacao/ConsultaDestinatarios.java` (porta), `notificacao/infraestrutura/{ConsumidorEventos,NotificacaoRepositorioJdbc,DestinatariosJdbc}.java`
- Modify: `aluno/Alunos.java` (`Optional<Contato> contato(UUID alunoId)` com nome e telefone), `academia/Academias.java` (`boolean notificacoesWhatsapp(UUID)`), `application.yml` (`spring.kafka.consumer.*`, `locgym.notificacao.consumidor-habilitado`)
- Test: `backend/src/test/java/com/locgym/notificacao/NotificacoesIT.java` (parte 1)

**Interfaces:**
- `record EventoRecebido(UUID eventoId, String tipo, UUID academiaId, Instant ocorridoEm, JsonNode dados)`
- `ServicoNotificacoes.registrar(EventoRecebido e): int` (quantas linhas novas)

- [ ] IT:
  - `cobrancaGeradaViraAvisoInApp` (envia o envelope no tópico com `KafkaTemplate` e espera com Awaitility);
  - `reentregaNaoDuplica`;
  - `whatsappDesligadoSoInApp`;
  - `whatsappLigadoCriaPendente`;
  - `telefoneInvalidoDescarta`;
  - `eventoDeAlunoInexistenteIgnorado`;
  - `mensagemMalformadaNaoTravaOConsumidor`;
  - `eventoIgnoradoNaoCriaNada` (`checkin.excluido`).
- [ ] Implementar: `@KafkaListener` por tópico da tabela §6.1 com ack após gravar; `insert … on conflict (evento_id, canal) do nothing`.
- [ ] Commit: `feat(notificacao): consumidor Kafka idempotente`.

### Task 3: Envio, canais, retentativa e APIs

**Files:**
- Create: `notificacao/aplicacao/CanalNotificacao.java` (porta: `void enviar(String destino, String texto)` que lança `FalhaDeEnvio(definitiva)`), `notificacao/infraestrutura/{CanalLog,CanalWhatsApp,AgendadorEnvio,WhatsAppConfig}.java`, `notificacao/web/{NotificacoesController,AvisosController}.java`
- Modify: `compartilhado/auditoria/AcaoAuditada.java` (+`NOTIFICACAO_REENVIADA`), academia (`notificacoesWhatsapp` no PUT e na auditoria)
- Test: `NotificacoesIT` (parte 2), `notificacao/infraestrutura/CanalWhatsAppTest.java`

- [ ] Testes:
  - `envioPeloCanalMarcaEnviada`;
  - `falhaReagendaComBackoff`;
  - `quintaFalhaViraFalhou`;
  - `reenviarSoDeFalhou`;
  - `avisosSoDoAluno` e `marcarLidos`;
  - `listaAdminComDestinoMascarado`;
  - RLS;
  - `CanalWhatsAppTest`: POST para `/{phoneId}/messages` com Bearer, template e parâmetro; 400 → definitiva; 503 → temporária.
- [ ] Implementar. O canal ativo é escolhido por `locgym.notificacao.whatsapp.token` vazio (LOG) ou preenchido (WhatsApp).
- [ ] Commit: `feat(notificacao): envio com retentativa, WhatsApp Cloud API e APIs`.

### Task 4: Frontend das notificações

**Files:**
- Create: `core/api/notificacoes.ts`, `paginas/aluno/avisos/meus-avisos.ts`, `paginas/admin/notificacoes/notificacoes-lista.ts` (+ specs)
- Modify: shell-aluno (item "Avisos" com badge de não lidos), shell-admin (menu), página Academia (chave WhatsApp), rotas

- [ ] Specs RED, implementação, `ng test && ng lint && ng build`.
- [ ] Commit: `feat(frontend): avisos do aluno e notificações no painel`.

### Task 5: PIX simulado, webhook e migration V10

**Files:**
- Create: `V10__pagamento_online.sql`, `pagamento/dominio/{PagamentoOnline,BrCode}.java`, `pagamento/aplicacao/{GatewayPagamento,ServicoPagamentoOnline}.java`, `pagamento/infraestrutura/{GatewayPagamentoSimulado,PagamentoOnlineJdbc,AssinaturaWebhook}.java`, `pagamento/web/{PixController,WebhookPagamentosController,SimuladorPixController}.java`
- Modify: `SegurancaConfig` (`/api/v1/webhooks/**` permitAll, CSRF não se aplica), `FiltroContextoTenant` (ignora `/api/v1/webhooks/**`), `application.yml` (`locgym.pagamento.segredo-webhook`)
- Test: `BrCodeTest`, `AssinaturaWebhookTest`, `PagamentoOnlineIT`

- [ ] Testes:
  - BR Code: campos `00`, `26` (GUI `br.gov.bcb.pix` + chave), `52`, `53=986`, `54`, `58=BR`, `59`, `60`, `62/05`, `63` com o CRC16 de um exemplo conhecido;
  - `PagamentoOnlineIT`:
    - `geraPixDaMaisAntiga`;
    - `mesmoPixNaSegundaChamada`;
    - `foraDeOrdem409`;
    - `cobrancaDeOutroAluno404`;
    - `webhookAssinaturaInvalida401`;
    - `webhookQuitaEAtivaMatricula`;
    - `webhookRepetidoNaoDuplica`;
    - `cobrancaJaQuitadaPorOutroMeio`;
    - `naoVazaEntreAcademias`;
    - `simuladorSoEmDevOuDemo`.
- [ ] Implementar.
- [ ] Commit: `feat(pagamento): PIX simulado com webhook assinado`.

### Task 6: Frontend do PIX

**Files:**
- Modify: `core/api/portal.ts` (`gerarPix`, `simularPagamento`), `paginas/aluno/pagamentos/meus-pagamentos.ts`
- Create: `componentes/dialogo-pix/dialogo-pix.ts` (QR do copia e cola via `qrcode`, botão copiar, botão "Simular pagamento (demonstração)" quando `simulavel`)

- [ ] Specs:
  - botão só na mais antiga em aberto;
  - diálogo mostra o copia e cola;
  - simular recarrega a lista.
- [ ] Commit: `feat(frontend): pagar com PIX no portal do aluno`.

### Task 7: Relatórios avançados

**Files:**
- Modify: `relatorio/aplicacao/{ConsultaRelatorios,ServicoRelatorios}.java`, `relatorio/infraestrutura/RelatoriosJdbc.java`, `relatorio/web/RelatoriosController.java`
- Create: `relatorio/aplicacao/Csv.java`
- Test: `CsvTest`, `RelatoriosAvancadosIT`
- Frontend: abas "Evasão" e "Mensal", e botões "Exportar CSV" em Relatórios

- [ ] Testes:
  - `evasaoListaQuemNaoTreinaHaNDias`, `evasaoIgnoraInativosECanceladas`;
  - `mensalTem12MesesComZeros`;
  - `csvFrequenciaPorAluno` (BOM, cabeçalho, `;`, vírgula);
  - `csvRecebimentos`;
  - `CsvTest.protegeInjecaoDeFormula`, `CsvTest.aspasEQuebraDeLinha`;
  - `dias` fora de 1–180 → 400.
- [ ] Commit: `feat(relatorio): evasão, evolução mensal e exportação CSV`.

### Task 8: PWA

**Files:**
- Modify: `frontend/angular.json` (serviceWorker, assets), `app.config.ts` (`provideServiceWorker('ngsw-worker.js', { enabled: !isDevMode(), registrationStrategy: 'registerWhenStable:30000' })`), `index.html` (manifest, theme-color)
- Create: `public/manifest.webmanifest`, `public/icons/*`, `ngsw-config.json` (só `assetGroups`), `componentes/aviso-atualizacao/aviso-atualizacao.ts` (+spec)
- Modify: `nginx.conf` (sem cache para `ngsw.json`, `ngsw-worker.js` e `index.html`)

- [ ] Spec do aviso de atualização (`SwUpdate` falso emite `VERSION_READY` → snackbar → `activateUpdate` + reload).
- [ ] Teste de build: `ng build` gera `ngsw.json` sem `dataGroups`.
- [ ] E2E: manifest acessível e service worker registrado no compose.
- [ ] Commit: `feat(frontend): PWA instalável`.

### Task 9: Produção e demo pública (preparação)

**Files:**
- Create: `docker-compose.prod.yml`, `deploy/Caddyfile`, `backend/src/main/resources/application-prod.yml`, `backend/src/main/java/com/locgym/compartilhado/config/SegredosDeProducao.java` (validação na subida do perfil `prod`), `backend/src/main/java/com/locgym/demo/ResetDemo.java`, `backend/src/main/resources/db/demo/limpeza.sql`, `docs/10-deploy.md`
- Modify: `application.yml` (Kafka SASL por variáveis), `.env.example`
- Test: `SegredosDeProducaoTest`, `ResetDemoIT`

- [ ] Testes:
  - `prodSemSegredosFalha`, `prodComSenhaPadraoFalha`;
  - `ResetDemoIT.recarregaAsAcademiasDeDemo`, `ResetDemoIT.naoTocaAcademiaComum`, `ResetDemoIT.apagaUsuariosCriadosNaDemo`.
- [ ] `docker compose -f docker-compose.yml -f docker-compose.prod.yml config` válido.
- [ ] Commit: `feat(infra): compose de produção com HTTPS, Kafka gerenciado e reset da demo`.

### Task 10: E2E, documentação e README

- [ ] E2E `pix.spec.ts`: aluno gera PIX, simula, a cobrança aparece paga e o aviso "Recebemos seu pagamento" aparece em Avisos.
- [ ] Docs: 02, 04, 05, 06, 07, 08, 09 (ADR-027..031), 10-deploy; README.
- [ ] Commit: `docs: documentação da Fase 6`.
