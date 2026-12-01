# Fase 5 (Portal e relatórios) — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** completar o portal do aluno, criar Dashboard e Relatórios no painel admin, carregar dados de demonstração no compose, cobrir os fluxos principais com E2E e polir o README.

**Architecture:**
- Endpoints `/api/v1/eu/*` nos módulos donos do dado.
- Novo módulo `relatorio` com consultas SQL de leitura (`NamedParameterJdbcTemplate`) sob RLS.
- Carga de demo por script SQL com datas relativas, no perfil `demo`.
- Frontend Angular com páginas standalone, signals e gráfico de barras em SVG próprio.
- E2E com Playwright contra o compose.

**Tech Stack:** Java 21, Spring Boot 4, Spring Modulith, PostgreSQL (RLS), Angular 22 + Material, Vitest, Playwright, GitHub Actions.

**Spec:** `docs/planejamento/fase-5-design.md`

## Global Constraints

- Datas de negócio em America/Sao_Paulo (`Calendario.hoje()`); datas `yyyy-MM-dd`, horas `HH:mm`; paginação `pagina`/`tamanho` 0-based; erros Problem Details.
- `/api/v1/eu/**` exige perfil ALUNO e `/api/v1/**` exige ADMIN; isso já está em `SegurancaConfig`. Os endpoints `/eu/*` **nunca** recebem id de aluno.
- Período: padrão `hoje−29..hoje`; `de > ate` ou intervalo maior que 366 dias retorna 400 `PERIODO_INVALIDO`.
- Frequência conta só check-ins ATIVO. Pontualidade = PONTUAL / check-ins com aula.
- Inadimplentes = alunos distintos com cobrança ATRASADO. Recebidos = PAGO com `data_pagamento` no período.
- Nenhuma migration nova, salvo índice comprovadamente necessário (V9).
- Camada `aplicacao` não depende de `infraestrutura`/`web` (ArchUnit); `ApplicationModules.verify()` verde.
- Perfil `demo` nunca ativo nos testes, exceto `CargaDemoIT`. Senha de demo `demo1234`; usuários com `deve_trocar_senha = false`.
- Commits Conventional Commits, terminando com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. Dia sem check-in no período deve aparecer com 0 na série por dia → `RelatoriosIT.frequenciaPorDiaPreencheDiasVazios`.
2. Check-in CORRIGIDO/EXCLUIDO e cobrança CANCELADO (abono) nunca entram em números → `RelatoriosIT.ignoraCorrigidosExcluidosEAbonos`.
3. Aluno com dois vínculos (aluno em A, admin em B) só vê dados de A em `/eu/*`; relatórios de B não contam A → `PortalAlunoIT.alunoSoVeOsProprios`, `RlsIT.relatoriosNaoVazamEntreAcademias`.
4. Aluno sem matrícula ou sem cobranças: o portal responde `vigente: null` e situação EM_DIA, sem 500 → `PortalAlunoIT.alunoSemMatricula`.
5. Reinício do backend com a demo já carregada não duplica nem falha → `CargaDemoIT.segundaExecucaoNaoMudaNada`.

---

### Task 1: Portal do aluno — backend (`/eu/matriculas`, `/eu/cobrancas`, `/eu/horarios`, `/eu/checkins`)

**Files:**
- Create: `backend/src/main/java/com/locgym/matricula/web/MinhasMatriculasController.java` e consulta na aplicação de matrícula (`ServicoMatriculas.doUsuarioAtual()` ou serviço novo `ServicoPortalMatricula`)
- Create: `backend/src/main/java/com/locgym/pagamento/web/MinhasCobrancasController.java` + `pagamento/aplicacao/ServicoMinhasCobrancas.java`
- Create: `backend/src/main/java/com/locgym/agenda/web/MeusHorariosController.java` (usa repositório de horário + `Professores.nomes`)
- Create: `backend/src/main/java/com/locgym/frequencia/web/MeusCheckinsController.java` (reusa `ServicoHistorico.listar` com o aluno do usuário + resumo)
- Test: `backend/src/test/java/com/locgym/PortalAlunoIT.java`

**Interfaces:**
- Consumes: `Alunos.idDoUsuario(UUID)`, `TenantContext.exigir().usuarioId()`, `Calendario.hoje()`.
- Produces (JSON):
  - `GET /api/v1/eu/matriculas` → `{vigente: {id, status, dataInicio, vigenteAte, planoNome, valor, periodicidade, suspensaDesde}|null, anteriores: [{id, status, dataInicio, vigenteAte, planoNome, motivo}]}`
  - `GET /api/v1/eu/cobrancas?pagina=0&tamanho=20` → `{situacao: {tipo: "EM_DIA"|"PENDENTE"|"ATRASADO", vencimentoMaisAntigo, diasDeAtraso, proxima: {vencimento, valor}|null}, itens: [{id, vencimento, periodoInicio, periodoFim, valor, status, dataPagamento, forma}], pagina, tamanho, total}`. Itens ordenados por vencimento desc.
  - `GET /api/v1/eu/horarios` → `[{diaSemana, inicio, fim, tipo, professorNome}]`: só ATIVOS, ordenados por dia e início.
  - `GET /api/v1/eu/checkins?de&ate&pagina&tamanho` → `{itens: [{data, hora, tipo, aulaInicio, professorNome, origem, pontualidade}], pagina, tamanho, total, resumo: {total, comAula, pontuais}}`: ATIVOS, data desc. `resumo` conta o período inteiro, não só a página.
  - Usuário com perfil ALUNO mas sem registro de aluno → 404 (como `/eu/aluno`).

- [ ] **Step 1: Escrever `PortalAlunoIT`**. Cenário via `DadosDeTeste`: academia, plano, aluno A com matrícula ATIVA, cobrança PAGA, PENDENTE e ATRASADO; aluno B na mesma academia com dados próprios; horários ATIVO e INATIVO; check-ins ATIVO, EXCLUIDO e livre. `calendario.definir(2026-11-23)`. Testes:
  - `matriculasDoAlunoLogado`: `vigente.status = ATIVA`, `vigenteAte = dataInicio+1 mês`, `anteriores` com a CANCELADA.
  - `cobrancasComSituacaoAtrasado`: tipo ATRASADO, `diasDeAtraso` = hoje − vencimento mais antigo, itens só do aluno A, ordem desc.
  - `situacaoPendenteSoComVencimentoEmAte7Dias`: PENDENTE vencendo em hoje+7 → PENDENTE; em hoje+8 → EM_DIA com `proxima` preenchida.
  - `horariosSoAtivosOrdenados`.
  - `checkinsSoAtivosComResumo`: EXCLUIDO fora; livre com campos de aula nulos; resumo `{total: 2, comAula: 1, pontuais: 1}`.
  - `alunoSoVeOsProprios`: B não vê nada de A em nenhum dos 4 endpoints.
  - `alunoSemMatricula`: `vigente = null`, `situacao.tipo = EM_DIA`, listas vazias.
  - `adminSemVinculoDeAluno403`.
- [ ] **Step 2: Rodar.** `./mvnw -B -q verify -Dit.test=PortalAlunoIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`. Expected: FAIL (404 nas rotas).
- [ ] **Step 3: Implementar os quatro endpoints.**
  - Situação financeira (spec §6.4): ATRASADO se existe ATRASADO (`vencimentoMaisAntigo`, `diasDeAtraso`); senão PENDENTE se existe PENDENTE com vencimento ≤ hoje+7; senão EM_DIA.
  - `proxima` = a PENDENTE/ATRASADO de menor vencimento.
  - As cobranças consideram todas as matrículas do aluno.
- [ ] **Step 4: Rodar o IT de novo.** Expected: PASS. Depois rodar `./mvnw -B verify`. Expected: verde.
- [ ] **Step 5: Commit** `feat(portal): endpoints do aluno para matrícula, cobranças, horários e check-ins`.

### Task 2: Módulo `relatorio` — backend

**Files:**
- Create: `backend/src/main/java/com/locgym/relatorio/package-info.java` (`@ApplicationModule`, sem dependências Java de outros módulos além de `compartilhado`)
- Create: `relatorio/aplicacao/ServicoRelatorios.java`, `relatorio/aplicacao/ConsultaRelatorios.java` (porta), `relatorio/aplicacao/Periodo.java`
- Create: `relatorio/infraestrutura/RelatoriosJdbc.java`
- Create: `relatorio/web/RelatoriosController.java`
- Test: `backend/src/test/java/com/locgym/relatorio/PeriodoTest.java`, `RelatoriosIT.java`; modify `compartilhado/tenancy/RlsIT.java`

**Interfaces:**
- Produces:
  - `record Periodo(LocalDate de, LocalDate ate)` com `static Periodo de(LocalDate de, LocalDate ate, LocalDate padraoDe, LocalDate padraoAte)` (lança `RequisicaoInvalidaException("PERIODO_INVALIDO", …)`) e `List<LocalDate> dias()`.
  - `GET /api/v1/relatorios/indicadores` → `{alunos: {ativos, inativos, cancelados}, matriculas: {PENDENTE, ATIVA, VENCIDA, SUSPENSA, CANCELADA}, inadimplentes, cobrancas: {pendentes: {qtd, valor}, atrasadas: {qtd, valor}}, recebidosNoMes: {qtd, valor}, checkinsHoje, frequencia30Dias: [{data, total}]}`. Todas as chaves de status presentes, com 0 quando vazio.
  - `GET /api/v1/relatorios/financeiro?de&ate` (padrão: mês corrente até hoje) → `{de, ate, recebidos: {qtd, valor, porForma: [{forma, qtd, valor}], porDia: [{data, valor}]}, pendentes: {qtd, valor}, atrasadas: {qtd, valor}}`. `porDia` tem todos os dias do período.
  - `GET /api/v1/relatorios/frequencia?de&ate&agrupar=dia|aluno|horario|professor&pagina&tamanho` → `{de, ate, agrupar, resumo: {total, livres, pontualidadePct}, linhas, pagina, tamanho, total}`. Linhas por modo:
    - `dia`: `{data, total, livres}`;
    - `aluno`: `{alunoId, nome, total, comAula, pontuais, ultimoCheckin}`, ordenado total desc, nome asc, paginado;
    - `horario`: `{horarioId|null, diaSemana, inicio, fim, tipo, aulas, presencas, mediaPorAula, pontualidadePct}`; linha livre com `horarioId = null`, `tipo = "Sem aula (livre)"`;
    - `professor`: `{professorId, nome, aulas, presencas, mediaPorAula, pontualidadePct}`.
  - `pontualidadePct` vale `null` quando não há check-in com aula; caso contrário, 0–100 com 1 casa. `agrupar` inválido → 400 `AGRUPAMENTO_INVALIDO`.

- [ ] **Step 1: `PeriodoTest`**: padrão quando ambos nulos; só `de` informado usa `padraoAte`; `de > ate` → PERIODO_INVALIDO; 367 dias → PERIODO_INVALIDO; 366 → ok; `dias()` inclusivo.
- [ ] **Step 2: `RelatoriosIT`** (cenário montado com `DadosDeTeste`, hoje = 2026-11-23):
  - `indicadoresContamPorStatus`: alunos 2 ATIVO, 1 INATIVO; matrículas por status; inadimplentes = alunos distintos (dois ATRASADO do mesmo aluno = 1); recebidos no mês.
  - `frequenciaPorDiaPreencheDiasVazios`: período de 7 dias com check-in só em 2 → 7 linhas.
  - `ignoraCorrigidosExcluidosEAbonos`.
  - `porHorarioUsaDadosDaAulaELinhaLivre`: alterar o `horario.inicio` depois de criar a aula; a linha mostra o início da aula; a linha livre existe.
  - `porProfessorUsaProfessorDaAula`: aula com professor P1, horário trocado para P2; conta para P1.
  - `porAlunoOrdenadoEPaginado`.
  - `financeiroPorFormaEPorDia`.
  - `periodoInvalido400` e `agrupamentoInvalido400`.
  - `alunoNaoAcessa403`.
- [ ] **Step 3: `RlsIT.relatoriosNaoVazamEntreAcademias`**: dados nas academias A e B; indicadores de A não contam B.
- [ ] **Step 4: Rodar os testes.** Expected: FAIL.
- [ ] **Step 5: Implementar.** Uma consulta SQL por bloco, com `generate_series` para preencher os dias. Serviço `@Transactional(readOnly = true)`.
- [ ] **Step 6: Rodar `./mvnw -B verify`.** Expected: verde, incluindo `ArquiteturaTest` e Modulith.
- [ ] **Step 7: Commit** `feat(relatorio): indicadores, relatório financeiro e de frequência`.

### Task 3: Carga de demonstração

**Files:**
- Create: `backend/src/main/resources/db/demo/carga.sql`
- Create: `backend/src/main/java/com/locgym/demo/CargaDemo.java` (`@Profile("demo")`, `@EventListener(ApplicationReadyEvent)`) e `demo/package-info.java` (módulo aberto só a `compartilhado`)
- Modify: `docker-compose.yml` (`SPRING_PROFILES_ACTIVE: ${LOCGYM_PERFIS:-dev,demo}`), `.env.example` (`LOCGYM_PERFIS`)
- Test: `backend/src/test/java/com/locgym/demo/CargaDemoIT.java`

**Interfaces:**
- Produces:
  - Academias de UUID fixo: Tatame Norte `00000000-0000-4000-8000-000000000001` e Equipe Litoral `00000000-0000-4000-8000-000000000002`.
  - Logins da spec §9: `admin@tatame.example`, `aluno@tatame.example`, `atrasado@tatame.example`, `multi@demo.example`, todos com senha `demo1234`.
  - `CargaDemo.carregar(): boolean`, que retorna false se a Tatame Norte já existe.

- [ ] **Step 1: `CargaDemoIT`** (`@ActiveProfiles` com `demo` somado aos perfis de teste; chama `carregar()` explicitamente):
  - `carregaUmaVez`;
  - `segundaExecucaoNaoMudaNada` (contagens iguais e retorno false);
  - `adminDemoEntraEVeIndicadores` (login `admin@tatame.example`/`demo1234`; ativos ≥ 20; inadimplentes ≥ 3; `frequencia30Dias` com algum dia > 0);
  - `alunoDemoFazCheckinPorQr` (login aluno → `/eu/qr-checkin` → admin `/checkins/qr` → 201 ou livre);
  - `multiTemDoisVinculos`;
  - `atrasadoApareceNaInadimplencia`;
  - `academiasIsoladas` (indicadores da Litoral não contam a Tatame).
- [ ] **Step 2: Rodar.** Expected: FAIL.
- [ ] **Step 3: Escrever `carga.sql`** com datas `current_date ± n`.
  - Usa `set_config('app.academia_id', '<uuid>', true)` antes de cada bloco de academia.
  - Senha: hash BCrypt de `demo1234`, gerado uma vez e conferido no teste de login.
  - Volumes conforme spec §9:
    - Tatame Norte: 4 professores (1 inativo), 3 planos, ~30 alunos (maioria ATIVO, alguns INATIVO, 1 CANCELADO), matrículas em todos os status, cobranças pagas com formas variadas nos últimos 3 meses, ~5 atrasados, 1 abono (CANCELADO com motivo) e ~12 horários.
    - Check-ins: 60 dias gerados com `generate_series`, com aula criada por horário/dia, horas coerentes com a tolerância de 10 min, alguns livres, 1 CORRIGIDO e 1 EXCLUIDO.
    - Equipe Litoral: pequena.
  - `CargaDemo` executa o script numa transação com `ScriptUtils`/`ResourceDatabasePopulator`, usando a conexão da aplicação (RLS ativo).
- [ ] **Step 4: Rodar o IT de novo.** Expected: PASS. Depois rodar `./mvnw -B verify`. Expected: verde.
- [ ] **Step 5: Commit** `feat(demo): carga de dados de demonstração no perfil demo`.

### Task 4: Frontend — APIs e componentes de gráfico

**Files:**
- Create: `frontend/src/app/core/api/portal.ts` (+ `.spec.ts`): `PortalApi` com `matriculas()`, `cobrancas(pagina, tamanho)`, `horarios()`, `checkins({de?, ate?, pagina, tamanho})`
- Create: `frontend/src/app/core/api/relatorios.ts` (+ `.spec.ts`): `RelatoriosApi` com `indicadores()`, `financeiro(de?, ate?)`, `frequencia(agrupar, de?, ate?, pagina?, tamanho?)`
- Create: `frontend/src/app/componentes/grafico-barras/grafico-barras.ts` (+ spec), com entradas `dados: {rotulo: string; valor: number}[]`, `orientacao: 'vertical'|'horizontal'` e `formato?: (v:number)=>string`
- Create: `frontend/src/app/componentes/cartao-indicador/cartao-indicador.ts` (+ spec), com entradas `titulo`, `valor`, `detalhe?` e `link?`

- [ ] **Step 1: Specs.**
  - APIs: URL e parâmetros, omitindo os vazios.
  - Gráfico:
    - `alturasProporcionaisAoMaior`;
    - `todosZerosNaoQuebra` (sem NaN);
    - `listaVaziaMostraMensagem` "Sem dados no período";
    - `cadaBarraTemAriaLabel` ("rótulo: valor");
    - `tabelaAcessivelComOsDados`.
  - Cartão: renderiza título, valor e link.
- [ ] **Step 2: Rodar `npx ng test --watch=false`.** Expected: FAIL.
- [ ] **Step 3: Implementar** com SVG `viewBox`, sem biblioteca.
- [ ] **Step 4: Rodar os testes de novo.** Expected: PASS.
- [ ] **Step 5: Commit** `feat(frontend): APIs do portal e de relatórios, gráfico de barras e cartão de indicador`.

### Task 5: Frontend — portal do aluno

**Files:**
- Create: `frontend/src/app/paginas/aluno/inicio/inicio-aluno.ts`, `plano/meu-plano.ts`, `pagamentos/meus-pagamentos.ts`, `horarios/meus-horarios.ts`, `frequencia/minha-frequencia.ts` (+ specs)
- Create: `frontend/src/app/paginas/aluno/proxima-aula.ts` (+ spec): `proximaAula(horarios: HorarioPortal[], agora: {data: string; hora: string}): {horario: HorarioPortal; data: string} | null`
- Modify: `layout/shell-aluno/shell-aluno.ts` (barra inferior no celular com `@media (max-width: 599px)` e abas no desktop; "Meus dados" no menu do avatar/toolbar), `app.routes.ts` (rota padrão `inicio`)

- [ ] **Step 1: Specs.**
  - `proximaAula`:
    - mesmo dia, mais tarde;
    - aula em andamento (antes do fim) conta;
    - domingo 22:00 → segunda;
    - sem horários → null.
  - Páginas:
    - Início mostra plano e situação "Atrasado há N dias", e botão para o QR;
    - Plano mostra vigente e histórico, com estado vazio "Você não tem matrícula ativa";
    - Pagamentos mostra chips de status e paginação;
    - Horários agrupa por dia e destaca hoje;
    - Frequência filtra o período e mostra o resumo.
- [ ] **Step 2: Rodar os specs.** Expected: FAIL.
- [ ] **Step 3: Implementar.** Moeda `pt-BR` e datas `dd/MM/yyyy`, como nas páginas existentes.
- [ ] **Step 4: Rodar `npx ng test --watch=false && npx ng lint && npx ng build`.** Expected: verdes.
- [ ] **Step 5: Commit** `feat(frontend): portal do aluno completo`.

### Task 6: Frontend — Dashboard e Relatórios

**Files:**
- Create: `frontend/src/app/paginas/admin/dashboard/dashboard.ts` (+ spec), `paginas/admin/relatorios/relatorios.ts` (+ spec)
- Modify: `app.routes.ts` (`admin` → `dashboard`; rotas `dashboard` e `relatorios`), `layout/shell-admin/shell-admin.ts` (Dashboard no topo do menu, Relatórios depois de Frequência)

- [ ] **Step 1: Specs.**
  - Dashboard:
    - cartões com os valores do mock;
    - link de inadimplentes para `/admin/inadimplencia`;
    - gráfico com 30 barras.
  - Relatórios:
    - troca de aba chama `frequencia` com o `agrupar` certo;
    - filtro de período reenvia `de`/`ate`;
    - 400 `PERIODO_INVALIDO` mostra a mensagem do problema;
    - `pontualidadePct` null aparece como "—".
- [ ] **Step 2: Rodar os specs.** Expected: FAIL.
- [ ] **Step 3: Implementar.**
- [ ] **Step 4: Rodar `npx ng test --watch=false && npx ng lint && npx ng build`.** Expected: verdes.
- [ ] **Step 5: Commit** `feat(frontend): dashboard e relatórios no painel admin`.

### Task 7: E2E com Playwright e job de CI

**Files:**
- Create: `e2e/package.json`, `e2e/playwright.config.ts` (baseURL `http://localhost:4200` ou `E2E_URL`), `e2e/testes/*.spec.ts`
- Modify: `.github/workflows/ci.yml` (job `e2e`, que depende de `docker`: `docker compose up -d --build --wait`, `npx playwright install --with-deps chromium`, `npx playwright test`, upload do relatório em falha)

- [ ] **Step 1: Escrever 4 specs** usando os logins de demo:
  - `admin-dashboard`: login → dashboard mostra "Alunos ativos" com número;
  - `matricula`: cadastra aluno novo → matricula no plano Mensal → status PENDENTE ou ATIVA na lista;
  - `pagamento`: registra o pagamento de uma cobrança pendente → status PAGO;
  - `checkin`: aluno abre "Meu QR Code", o teste lê o token pela API `/eu/qr-checkin` com o token do aluno, admin cola o código na Recepção → mensagem de sucesso.
- [ ] **Step 2: Rodar contra o compose local** com `docker compose up -d --build --wait && cd e2e && npx playwright test`. Expected: 4 passed.
- [ ] **Step 3: Commit** `test(e2e): fluxos principais com Playwright e job de CI`.

### Task 8: Documentação e README

**Files:**
- Modify: `README.md`, `docs/02-requisitos-funcionais.md` (RF10, RF11, RF12 ✅), `docs/05-arquitetura.md` (módulo `relatorio`, pacote `demo`), `docs/06-api.md` (endpoints novos), `docs/08-roadmap.md` (Fase 5 concluída, Fase 6 próxima), `docs/09-decisoes-tecnicas.md` (ADR-024 relatórios por SQL de leitura, ADR-025 carga de demo por SQL relativo, ADR-026 gráficos SVG sem biblioteca)
- Create: `docs/imagens/*.png` (prints tirados com Playwright do compose com demo: dashboard, relatórios, recepção, portal no celular 390×844)

- [ ] **Step 1: Atualizar os documentos.**
  - README:
    - pitch;
    - prints;
    - diagrama Mermaid;
    - "Como rodar" com a tabela de logins, o aviso de senhas públicas e `LOCGYM_PERFIS=dev` para subir vazio;
    - E2E.
- [ ] **Step 2: Gerar os prints** com um script Playwright (`e2e/prints.ts`).
- [ ] **Step 3: Commit** `docs: documentação da Fase 5`.
