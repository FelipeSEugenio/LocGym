# Fase 7 (Identidade visual "Ponteira") — Plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** aplicar a identidade "Ponteira" ao frontend (tema, ponteira, página inicial, login, painel responsivo, portal com meta em graus, modo escuro, ícones e prints) e corrigir as pendências que o visitante da demo pode ver.

**Architecture:**
- Tema do Material 3 gerado a partir das cores da marca, mais Barlow e `color-scheme: light dark`.
- Componente próprio `app-ponteira` para logo e progresso.
- Três endpoints pequenos no backend: status do PIX, logins da demonstração e 400 no webhook.

**Tech Stack:** Angular 22 + Material 3, Vitest, Playwright, Spring Boot 4.

**Spec:** `docs/planejamento/fase-7-visual-design.md`

## Global Constraints

- **Cores:**
  - faixa `#1B1C21`, ponteira `#C8102E`, kimono `#1D3F8F`, névoa `#EEF1F6`;
  - o vermelho só marca ação principal, atraso, falha e item ativo.
- **Fontes:** Barlow Condensed (títulos e números) e Barlow (texto), carregadas do Google Fonts.
- **Contraste:** ≥ 4,5:1 nos temas claro e escuro.
- **Acessibilidade e testes:**
  - os papéis e rótulos ARIA usados pelos E2E não mudam: "Entrar", "Relatórios", "Pagar com PIX" e similares;
  - os 181 testes do frontend continuam verdes.
- **Meta:** 4 graus = 12 treinos no mês; graus = `min(4, floor(treinos/3))`.
- **Responsivo:** menu admin em gaveta abaixo de 900 px.
- **Commits:** Conventional Commits com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. Cores fixas claras (`#fff`, chips) ficando ilegíveis no modo escuro: as páginas do portal e as listas precisam ser legíveis com `prefers-color-scheme: dark`. O print escuro é conferido na Task 8.
2. Gaveta do menu admin no celular precisa fechar ao navegar. Teste: `ShellAdmin.fechaAGavetaAoNavegarNoModoCelular`.
3. Consulta do status do PIX não pode continuar depois de o diálogo fechar. Teste: `DialogoPix.paraDeConsultarAoFechar`.
4. Resposta atrasada de um período antigo não pode sobrescrever o atual nos Relatórios. Teste: `Relatorios.respostaAntigaEhDescartada`.
5. Página inicial sem o perfil demo (404) não mostra logins. Teste: `Inicio.semDemonstracaoNaoMostraLogins`.

---

### Task 1: Backend — status do PIX, logins da demonstração, webhook 400
**Files:** `pagamento/web/PixController.java` (GET), `ServicoPagamentoOnline.statusDoPix(String idExterno): String`, `demo/DemonstracaoController.java` (`@Profile("demo")`, `GET /api/v1/publico/demonstracao` → `{logins:[{email, papel, descricao}]}`), `SegurancaConfig` e `FiltroContextoTenant` (permitir e ignorar `/api/v1/publico/**`), `ServicoPagamentoOnline.processarWebhook` (`pagoEm` inválido → `RequisicaoInvalidaException("WEBHOOK_INVALIDO")`).
**Tests:**
- `PagamentoOnlineIT`:
  - `statusDoPixSoDoProprioAluno` (CRIADO, depois PAGO; outro aluno recebe 404);
  - `webhookComPagoEmInvalido400`.
- `CargaDemoIT.demonstracaoListaOsLogins` (200, 4 logins, sem senha no corpo).
- `DemonstracaoForaDoPerfilIT`: 404 sem o perfil demo. Pode ficar num IT já existente sem o perfil demo, por exemplo `LocGymApplicationIT`.
- [ ] RED → implementar → GREEN → `./mvnw -B verify` → commit `feat: status do PIX, logins da demonstração e webhook 400 para data inválida`.

### Task 2: Tema Ponteira
**Files:**
- `frontend/src/_tema.scss`, gerado por `npx ng generate @angular/material:theme-color --primary-color=#C8102E --tertiary-color=#1D3F8F --neutral-color=#1B1C21 --directory=src/` e renomeado conforme o schematic;
- `styles.scss`:
  - `mat.theme(color: (primary, tertiary) do arquivo gerado, theme-type: color-scheme)`;
  - `typography: (plain-family: Barlow, brand-family: 'Barlow Condensed')`;
  - `body { color-scheme: light dark }`;
  - tokens globais `--faixa`, `--ponteira`, `--kimono` e `--nevoa`, e classe `.titulo` em Barlow Condensed 800;
- `index.html`: fontes;
- `paginas/admin/listas.scss`, `paginas/aluno/portal.scss` e os demais estilos com cor fixa: trocar por `var(--mat-sys-*)` ou `light-dark()` (chips: fundos `color-mix` com o tom do status).
**Tests:** `ng test`, `ng lint` e `ng build` verdes. O teste visual vem na Task 8.
- [ ] Commit `feat(frontend): tema Ponteira (cores, Barlow, modo escuro)`.

### Task 3: Componente `app-ponteira` e meta em graus
**Files:**
- `componentes/ponteira/ponteira.ts` (+spec): entradas `graus: number` (0–4, limitado), `destaque: number` (0–1, padrão 0.34) e `altura: number` (px, padrão 12); `role="img"`; `aria-label` "N de 4 graus";
- `paginas/aluno/meta-treinos.ts` (+spec): `metaDoMes(treinos: number): { graus: number; faltam: number; completa: boolean }`, com META = 12.
**Tests:**
- ponteira: renderiza N graus e limita a valores fora de 0–4 (-1 vira 0, 7 vira 4); `aria-label` correto;
- `metaDoMes`:
  - 0 → 0 graus, faltam 12;
  - 2 → 0 graus, faltam 10;
  - 3 → 1 grau;
  - 11 → 3 graus, faltam 1;
  - 12 → 4 graus, completa;
  - 20 → 4 graus, faltam 0.
- [ ] RED → GREEN → commit `feat(frontend): componente ponteira e meta de treinos em graus`.

### Task 4: Página inicial, login e cadastro
**Files:**
- `paginas/inicio/*`:
  - faixa grafite com ponteira, título "Sua academia em dia, do tatame ao caixa." e botões Entrar e Criar minha academia;
  - três blocos (recepção por QR Code, cobrança e PIX, relatórios), cada um com um SVG simples;
  - bloco de demonstração vindo de `GET /api/v1/publico/demonstracao`;
  - status do backend no rodapé;
- `paginas/login/*` e `paginas/cadastro-administrador/*`: layout dividido (faixa à esquerda, formulário à direita; empilha abaixo de 720 px). Os rótulos dos campos e dos botões não mudam.
- `core/api/publico.ts` (`demonstracao(): Observable<{logins: LoginDemo[]}>`).
**Tests:**
- `Inicio`:
  - `mostraLoginsDaDemonstracao`;
  - `semDemonstracaoNaoMostraLogins` (404);
  - os testes existentes de navegação continuam verdes.
- `Login`: os existentes verdes.
- [ ] Commit `feat(frontend): página inicial e entrada na identidade Ponteira`.

### Task 5: Painel admin responsivo e dashboard
**Files:**
- `layout/shell-admin/shell-admin.ts`:
  - `BreakpointObserver` com `(max-width: 899px)` → `mat-sidenav` `mode="over"`, fechado e com botão de menu na toolbar; fecha ao navegar;
  - acima disso, `mode="side"` aberto;
  - menu grafite (`--faixa`), item ativo com barra vermelha à esquerda;
  - logo: `app-ponteira` + "LocGym".
- `paginas/admin/dashboard/dashboard.ts` e `componentes/cartao-indicador`: número em Barlow Condensed 800 com borda superior de 3 px (faixa; ponteira quando `alerta`).
**Tests:**
- `ShellAdmin`:
  - `modoCelularUsaGaveta`;
  - `fechaAGavetaAoNavegarNoModoCelular`;
  - `modoDesktopMantemMenuAberto`.

  Os três com `BreakpointObserver` falso.
- Os testes do Dashboard continuam verdes.
- [ ] Commit `feat(frontend): painel admin responsivo e dashboard Ponteira`.

### Task 6: Portal do aluno e estados de erro
**Files:**
- `paginas/aluno/inicio/inicio-aluno.ts`:
  - cartão "Treinos neste mês" com `app-ponteira` e o texto da meta (dados de `/eu/checkins`, de = dia 1 do mês);
  - alerta de atraso em destaque;
  - botão do QR em vermelho;
  - `error` em todas as chamadas, com mensagem.
- `meus-horarios.ts`, `meu-plano.ts`, `meus-pagamentos.ts` e `minha-frequencia.ts`: mensagem de erro também depois de filtrar ou paginar; a página só muda quando a resposta chega.
- `shell-aluno`: topo com a ponteira.
**Tests:**
- `InicioAluno`: `metaEmGrausDoMes` (o mock devolve `resumo.total` = 7 → 2 graus, "Faltam 5 treinos") e `erroAoCarregarMostraMensagem`;
- `MeusPagamentos`: `erroAoPaginarMantemAPaginaEMostraMensagem`;
- `MeusHorarios`: `erroMostraMensagem`;
- `MinhaFrequencia`: `erroAoFiltrarMostraMensagem`.
- [ ] Commit `feat(frontend): portal com meta em graus e estados de erro`.

### Task 7: Relatórios sem dados velhos e diálogo do PIX que percebe o pagamento
**Files:**
- `paginas/admin/relatorios/relatorios.ts`: um `Subject<FiltroPeriodo>` por bloco com `switchMap`; em erro, o bloco é limpo (`set(null)`) e a mensagem aparece.
- `core/api/portal.ts`: `statusPix(idExterno): Observable<{status: 'CRIADO'|'PAGO'|'EXPIRADO'}>`.
- `componentes/dialogo-pix/dialogo-pix.ts`:
  - `interval(5000)` + `switchMap(statusPix)` até PAGO, então `close('pago')`;
  - EXPIRADO mostra "Este PIX expirou. Gere outro.";
  - para ao fechar (`takeUntilDestroyed`).
**Tests:**
- `Relatorios`: `respostaAntigaEhDescartada` (dois filtros seguidos; a primeira resposta chega depois e é ignorada) e `erroLimpaOBloco`;
- `DialogoPix`: `fechaComoPagoQuandoOStatusMuda` (fake timers) e `paraDeConsultarAoFechar`.
- [ ] Commit `fix(frontend): relatórios descartam respostas antigas e diálogo do PIX percebe o pagamento`.

### Task 8: Ícones, prints, E2E e documentação
- **Ícones:** regerar com PIL os 4 ícones da PWA e o `favicon.ico` com a ponteira (fundo faixa, ponteira vermelha com graus).
- **E2E:**
  - os 5 atuais verdes;
  - `pwa.spec` confere `theme_color` `#1b1c21`;
  - `manifest.webmanifest`: `theme_color` e `background_color`.
- **Prints:** `prints.spec` refaz os prints e acrescenta `dashboard-escuro.png` (`colorScheme: 'dark'`) e `portal-inicio-escuro.png`. Conferir os prints nos dois temas e corrigir contraste se preciso.
- **Documentação:**
  - README: prints novos, linha sobre a identidade e o modo escuro;
  - `docs/05-arquitetura.md`: frontend;
  - `docs/09-decisoes-tecnicas.md`: ADR-032, identidade "Ponteira" sobre o tema do Material 3;
  - `docs/08-roadmap.md`: Fase 7.
- [ ] Commit `docs: identidade Ponteira, prints e documentação da Fase 7`.
