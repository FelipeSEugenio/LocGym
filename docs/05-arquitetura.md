# 05 — Arquitetura

## Visão de containers

```mermaid
flowchart LR
    browser([Navegador]) -->|HTTP :4200| nginx[frontend<br/>nginx + SPA Angular]
    nginx -->|/api, /actuator/health| backend[backend<br/>Spring Boot 4 / Java 21]
    backend -->|JPA / Flyway| pg[(PostgreSQL 17)]
    backend -->|outbox relay| kafka[(Apache Kafka 4.3<br/>KRaft)]
    kafka -.->|consumidores<br/>(notificação, Fase 2+)| backend
```

- O navegador fala **só com o nginx**; o nginx faz proxy de `/api` e `/actuator/health` para o backend usando o DNS do Docker (re-resolvido a cada 10 s, sobrevive a reinícios do backend).
- O **frontend não depende do Kafka**; o backend fica *ready* sem o Kafka (ver [ADR-004](09-decisoes-tecnicas.md)).

## Backend: monolito modular

Um único deployable dividido em módulos de negócio verificados pelo **Spring Modulith** (`ApplicationModules.verify()` em `ArquiteturaTest`).

| Módulo | Responsabilidade | Fase |
|---|---|---|
| `compartilhado` | Infra técnica aberta a todos: eventos/outbox, tratamento de erros | ✅ 1 |
| `identidade` | Usuários, login, JWT, refresh, vínculos, filtro de contexto | ✅ 2 |
| `academia`, `aluno`, `professor`, `plano` | Cadastros | ✅ 2 |
| `pagamento` | Cobranças, registro de pagamento, abono | ✅ 3 |
| `matricula` | Matrículas, vigência, rotina diária, inadimplência | ✅ 3 |
| `agenda` | Horários e aulas (API pública `Agenda`: aulas abertas, garantir aula) | ✅ 4 |
| `frequencia` | Token do QR, check-in, presença manual, correção, histórico | ✅ 4 |
| `relatorio` | Dashboard e relatórios: consultas SQL de leitura sobre as tabelas dos outros módulos, sob RLS (ADR-024) | ✅ 5 |
| `demo` | Carga das academias de demonstração no perfil `demo` (script SQL com datas relativas, ADR-025) | ✅ 5 |
| `notificacao` | Consumidor Kafka idempotente, avisos IN_APP e WhatsApp (porta `CanalNotificacao`: Cloud API ou log), envio com retentativa | ✅ 6 |

### Camadas (Clean Architecture) dentro de cada módulo

```
com.locgym.<modulo>
├── dominio          entidades e regras — sem Spring, JPA ou Jackson
├── aplicacao        casos de uso e portas — não conhece infraestrutura nem web
├── infraestrutura   adaptadores: JPA, Kafka, agendamentos
└── web              controllers e DTOs REST
```

Regras verificadas por ArchUnit: `dominio` não depende de framework nem de outras camadas; `aplicacao` não depende de `infraestrutura` nem de `web`. Módulos conversam por API pública ou eventos — nunca pelos repositórios uns dos outros.

### Matrícula × pagamento (Fase 3)

- Dependência única `matricula → pagamento` (API pública `pagamento.Cobrancas`); `ApplicationModules.verify()` garante que não há ciclo.
- A volta (pagamento → vigência) é um evento Spring **síncrono** (`CobrancaQuitada`) tratado por `matricula` **na mesma transação**: o aluno que pagou nunca aparece vencido; se a extensão da vigência falhar, o pagamento é desfeito. O Kafka recebe `pagamento.registrado`/`matricula.renovada` só para fora (notificações, relatórios).
- A cobrança é lida com `SELECT … FOR UPDATE` na quitação: pagamentos simultâneos da mesma cobrança se enfileiram (um 200, um 409).
- Inadimplência e listagem de matrículas são **consultas de leitura** (SQL juntando pagamento, aluno, plano), sob RLS.

### Rotina diária multi-tenant

`AgendadorRotinaDiaria` (`@Scheduled` 00:05 America/Sao_Paulo + ShedLock) chama `RotinaDiaria`, que percorre as academias ATIVAS e processa **cada uma numa transação própria com o contexto daquela academia** (`ContextoTenant.sistema`) — o RLS continua valendo; a aplicação nunca usa um papel que ignore RLS. Falha numa academia é registrada (log + métrica `locgym.rotina_diaria.falhas{academia}`) e não impede as demais. No perfil `dev`, `POST /api/v1/dev/rotina-diaria` executa a rotina na hora.

### Agendamento (Fase 6)

`compartilhado/agendamento` liga `@EnableScheduling` e o ShedLock (tabela `shedlock`, relógio do banco) para todos os módulos. Cada tarefa roda em uma instância por vez:
- rotina diária (00:05);
- envio de avisos (a cada 30 s);
- reset da demonstração (cron opcional).

### Pagamento online (Fase 6)

`pagamento` expõe a porta `GatewayPagamento`; hoje o adaptador é um provedor simulado, que gera um BR Code EMV válido.

O webhook `POST /api/v1/webhooks/pagamentos/simulado` é público e vale pela assinatura HMAC do corpo. Ele acha a academia pela função `security definer`, assume o contexto `sistema` dela e quita pelo `ServicoCobrancas`, na mesma transação que marca o PIX como PAGO.

### Data de negócio

`Calendario.hoje()` = data em **America/Sao_Paulo**; todas as regras de vencimento usam essa data (nunca a data UTC). Nos testes, a data de negócio é controlada por `CalendarioDeTeste`, sem mexer no relógio técnico (JWT, outbox, auditoria).

## Eventos

Transactional outbox → Kafka: detalhes em [07 — Eventos](07-eventos.md).

## Multi-tenancy (Fase 2)

```mermaid
sequenceDiagram
    participant N as Navegador
    participant F as FiltroContextoTenant
    participant DB as PostgreSQL (locgym_app)
    participant S as Caso de uso
    N->>F: Bearer JWT + X-Academia-Id + X-Perfil
    F->>DB: vinculos_do_usuario(usuario)  (SECURITY DEFINER)
    alt sem vínculo nesse perfil
        F-->>N: 403 SEM_VINCULO
    else academia inativa e escrita
        F-->>N: 409 ACADEMIA_INATIVA
    else ok
        F->>S: TenantContext = (academia, perfil, usuário) + ROLE_<perfil>
        S->>DB: início da transação: set_config('app.academia_id', academia, true)
        S->>DB: JPA com @TenantId (academia_id preenchido e filtrado)
        Note over DB: RLS forçado confere academia_id em toda linha
    end
```

- **Duas camadas:** Hibernate `@TenantId` (`EntidadeDeTenant`) e Row-Level Security forçado. Mesmo SQL nativo só enxerga a academia da transação.
- **Contexto por requisição:** `TenantContext` é definido pelo filtro e sempre limpo no fim; o vínculo é consultado no banco a cada requisição (remoções valem na hora).
- **Papel `locgym_app`:** a aplicação nunca conecta com um papel que ignore o RLS — nem nos testes.
- **Tabelas globais** (`usuario`, `academia`, `administrador_academia`, `refresh_token`) ficam sem RLS e são acessadas sempre pela academia do contexto ou pelo próprio usuário.
- **Auditoria** grava na mesma transação; para operações fora do contexto da academia afetada (criação de academia), há `registrarNaAcademia`.

## Frontend

Angular 22 (standalone, signals), Angular Material, rotas com carregamento sob demanda:

| Rota | Conteúdo | Fase |
|---|---|---|
| `/` | Página inicial com status do backend | ✅ 1 |
| `/login`, `/criar-academia`, `/trocar-senha`, `/selecionar-academia`, `/nova-academia` | Sessão e escolha de academia | ✅ 2 |
| `/admin/{alunos,professores,planos,administradores,academia}` | Painel por módulos | ✅ 2 |
| `/aluno/meus-dados` | Dados cadastrais do aluno (somente leitura) | ✅ 2 |
| `/admin/{matriculas,cobrancas,inadimplencia}` | Matrículas, cobranças e inadimplência | ✅ 3 |
| `/admin/{agenda,recepcao,frequencia}`, `/aluno/meu-qr` | Grade, recepção com câmera, histórico e QR do aluno | ✅ 4 |
| `/admin/{dashboard,relatorios}` | Dashboard (página inicial do painel) e relatórios com gráficos SVG próprios (ADR-026) | ✅ 5 |
| `/aluno/{inicio,plano,pagamentos,horarios,frequencia}` | Portal do aluno mobile-first (barra inferior no celular) | ✅ 5 |
| `/aluno/avisos`, `/admin/notificacoes`, "Pagar com PIX", abas Evasão/Mensal e CSV | Avisos, notificações, PIX e relatórios avançados | ✅ 6 |
| PWA | `manifest.webmanifest`, ícones e `@angular/service-worker` (só o app shell em cache; aviso de nova versão) | ✅ 6 |
| `/` (página pública), entrada, `layout/` | Identidade "Ponteira": tema do Material 3 em `src/_tema.scss` (gerado pelo schematic `theme-color`), tokens de estado com `light-dark()` em `styles.scss`, componentes `ponteira` e `tela-entrada`, menu admin em gaveta abaixo de 900 px | ✅ 7 |

## Infraestrutura

- `docker-compose.yml`: postgres, kafka, backend, frontend (+ `kafka-ui` no profile `tools`), com healthchecks; o backend espera o Postgres saudável e o Kafka apenas iniciado, e o frontend espera só o backend ter iniciado — nenhum dos dois depende da saúde do Kafka.
- Imagens multi-stage; backend roda como usuário não-root (uid 10001).
- CI (GitHub Actions): backend (`./mvnw verify`), frontend (lint, testes, build) e build das imagens.
