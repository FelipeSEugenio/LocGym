# LocGym

[![CI](https://github.com/FelipeSEugenio/LocGym/actions/workflows/ci.yml/badge.svg)](https://github.com/FelipeSEugenio/LocGym/actions/workflows/ci.yml)

Sistema web **multi-tenant** de gestão para academias de Jiu-Jitsu: alunos, planos, matrículas com cobrança recorrente, inadimplência, grade de horários, check-in por QR Code, portal do aluno instalável no celular, pagamento por PIX, avisos por WhatsApp e relatórios. Os dados de cada academia ficam isolados na aplicação **e** no banco.

Projeto de portfólio: um comando sobe tudo (Postgres, Kafka, backend e frontend), com academias de demonstração prontas para explorar.

![Página inicial do LocGym](docs/imagens/inicio.png)

| Painel (claro) | Painel (escuro) |
|---|---|
| ![Dashboard do painel administrativo](docs/imagens/dashboard.png) | ![Dashboard no modo escuro](docs/imagens/dashboard-escuro.png) |

## Destaques

- **Isolamento entre academias em duas camadas:**
  - filtro de tenant do Hibernate (`@TenantId`);
  - **Row-Level Security do PostgreSQL** com `FORCE`, com a aplicação conectando por um papel sem `BYPASSRLS`.
- **Monolito modular** (Spring Modulith) com Clean Architecture por módulo; as fronteiras são verificadas em teste (Modulith + ArchUnit).
- **Eventos de domínio no Kafka via transactional outbox**: ordem preservada, retry e at-least-once. O backend continua de pé com o Kafka fora do ar.
- **Cobrança recorrente com recuperação de meses parados** e rotina diária multi-tenant com ShedLock. A inadimplência é derivada, não armazenada.
- **Check-in por QR Code rotativo assinado** (HMAC-SHA256, renovado a cada 30 s, aceito por 60 s), lido pela câmera na recepção. A escolha da aula e a pontualidade são automáticas.
- **Portal do aluno mobile-first, instalável (PWA)** e **relatórios** de alunos, matrículas, financeiro, frequência (por dia, aluno, horário e professor), risco de evasão e evolução mensal, com exportação CSV. Os relatórios são consultas SQL de leitura sob RLS e os gráficos são SVG, sem biblioteca.
- **Consumidor Kafka idempotente:** eventos de cobrança, pagamento, matrícula e check-in viram avisos no portal e por **WhatsApp Cloud API**, com retentativa. Sem credenciais, os avisos externos vão para o log.
- **PIX com webhook assinado:** BR Code EMV válido, confirmação por HMAC, idempotente, quitando pelo fluxo normal. O provedor é simulado, atrás de uma porta pronta para um real.
- **Pronto para publicar:** compose de produção com HTTPS automático (Caddy), perfil `prod` que exige os segredos, Kafka gerenciado por SASL e reset diário da demo. Veja o [guia](docs/10-deploy.md).
- **Identidade própria, "Ponteira":**
  - vem da ponta da faixa preta: grafite, vermelho da ponteira e os graus brancos, usados no logo e na meta de treinos do aluno;
  - Barlow Condensed;
  - modo escuro automático;
  - tudo como tema do Angular Material 3, sem reescrever componentes.
- **Testes em quatro níveis**:
  - unidade;
  - integração com Testcontainers (Postgres e Kafka reais);
  - arquitetura;
  - **E2E com Playwright** contra o compose.

  Tudo roda no GitHub Actions.

| Portal do aluno (celular) | Modo escuro | Pagar com PIX |
|---|---|---|
| ![Início do portal do aluno](docs/imagens/portal-inicio.png) | ![Portal no modo escuro](docs/imagens/portal-inicio-escuro.png) | ![PIX no portal](docs/imagens/portal-pix.png) |

| Relatórios | Risco de evasão | Notificações |
|---|---|---|
| ![Relatório de frequência](docs/imagens/relatorios.png) | ![Alunos em risco de evasão](docs/imagens/relatorio-evasao.png) | ![Notificações enviadas](docs/imagens/notificacoes.png) |

## Como rodar

Pré-requisito: **Docker** com Docker Compose.

```bash
cp .env.example .env
docker compose up -d --build --wait
```

Abra **http://localhost:4200** e entre com um dos logins de demonstração:

| E-mail | Senha | O que mostra |
|---|---|---|
| `admin@tatame.example` | `demo1234` | Painel da academia **Tatame Norte**: dashboard, relatórios, recepção, matrículas, cobranças… |
| `aluno@tatame.example` | `demo1234` | Portal do aluno em dia: plano, pagamentos, horários, frequência e QR Code |
| `atrasado@tatame.example` | `demo1234` | Aluno com pagamento atrasado (ainda na carência): o alerta aparece no portal e na recepção |
| `multi@demo.example` | `demo1234` | Uma pessoa com dois vínculos: aluno na Tatame Norte e administrador da **Equipe Litoral**, com troca de academia no topo |

> As senhas de demonstração são **públicas**. A carga roda uma única vez, na primeira subida, com datas relativas a hoje: a demo nunca "envelhece". Para subir **sem** dados de demonstração, use `LOCGYM_PERFIS=dev docker compose up -d --build --wait` (ou ajuste no `.env`). Para recomeçar do zero: `docker compose down -v`.

| O quê | Onde |
|---|---|
| Aplicação | http://localhost:4200 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Health check | http://localhost:8080/actuator/health |
| Métricas | http://localhost:8080/actuator/prometheus |
| Kafka UI (opcional) | `docker compose --profile tools up -d` → http://localhost:8081 |

**Para testar o check-in:**
1. Abra o "QR Code" do aluno num celular ou numa aba.
2. Na tela **Recepção** do admin, aponte a câmera para o QR, ou cole o código.

A câmera do navegador só funciona em `localhost` ou HTTPS.

**Para testar o PIX e os avisos:**
1. Entre como `atrasado@tatame.example` e, em **Pagamentos**, use **Pagar com PIX** → **Simular pagamento (demonstração)**. A cobrança fica paga e a matrícula é regularizada.
2. Em poucos segundos aparece o aviso "Recebemos seu pagamento" no sino. O caminho foi evento → outbox → Kafka → consumidor.
3. O admin vê tudo em **Notificações**.

**Para criar a sua própria academia:** clique em **Criar minha academia** na tela inicial.

| Variável (`.env`) | Para quê |
|---|---|
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | Dono do schema, usado pelas migrations. |
| `DB_APP_USER` / `DB_APP_PASSWORD` | Papel da aplicação (`locgym_app`), sem permissão para ignorar o RLS. |
| `LOCGYM_PERFIS` | `dev,demo` (padrão) carrega a demonstração; `dev` sobe vazio. |
| `JWT_CHAVE_PRIVADA` (opcional) | Chave RSA (PEM PKCS#8) que assina os tokens. Sem ela, uma chave temporária é gerada a cada subida e as sessões não sobrevivem a reinícios. |
| `CHECKIN_CHAVE_QR` (opcional) | Chave HMAC do QR de check-in (Base64 de 32 bytes: `openssl rand -base64 32`). Sem ela, uma temporária é gerada a cada subida. |
| `GATEWAY_SEGREDO_WEBHOOK` (opcional) | Segredo HMAC do webhook de pagamento (≥ 32 caracteres). Sem ele, um temporário é gerado a cada subida. |
| `WHATSAPP_TOKEN` / `WHATSAPP_PHONE_ID` (opcionais) | WhatsApp Cloud API (template `locgym_aviso`). Sem eles, os avisos externos só aparecem no log. Cada academia liga o envio em **Academia**. |

Parar: `docker compose down`. Os dados ficam nos volumes; `docker compose down -v` apaga tudo.

## Arquitetura

```mermaid
flowchart LR
    browser([Navegador]) -->|:4200| nginx[frontend<br/>nginx + Angular]
    nginx -->|/api, /actuator/health| backend[backend<br/>Spring Boot]
    backend -->|JPA / JDBC sob RLS| pg[(PostgreSQL)]
    backend -->|outbox relay| kafka[(Kafka)]
    subgraph backend_modulos [Módulos do backend]
      direction TB
      identidade --- academia --- aluno --- professor --- plano
      matricula --- pagamento --- agenda --- frequencia --- relatorio
    end
```

Monolito modular com Clean Architecture por módulo (`dominio`, `aplicacao`, `infraestrutura`, `web`). Os módulos se falam por APIs públicas e eventos. Os relatórios são a exceção documentada: leem as tabelas por SQL, sempre sob RLS.

Detalhes em [docs/05-arquitetura.md](docs/05-arquitetura.md); as justificativas estão nas [decisões técnicas](docs/09-decisoes-tecnicas.md), em formato ADR.

## Stack

| Camada | Tecnologia |
|---|---|
| Frontend | Angular 22 (standalone + signals), Angular Material, Vitest, ESLint |
| Backend | Java 21, Spring Boot 4.2, Spring Security (JWT RS256), Spring Modulith, Spring Data JPA/Hibernate (`@TenantId`), Flyway, springdoc-openapi |
| Dados | PostgreSQL 17 com Row-Level Security |
| Mensageria | Apache Kafka 4.3 (KRaft), transactional outbox |
| Testes | JUnit 5, Testcontainers, ArchUnit, Vitest, Playwright |
| Infra | Docker, Docker Compose, GitHub Actions |

## Desenvolvimento

Pré-requisitos adicionais: **JDK 21** e **Node 24**. O Docker continua necessário para os testes de integração.

```bash
# Backend: testes unitários, de arquitetura e de integração (Testcontainers)
cd backend && ./mvnw verify

# Frontend
cd frontend && npm ci
npx ng lint && npx ng test --watch=false && npx ng build
npx ng serve            # http://localhost:4200, com proxy para o backend em :8080

# E2E (com o compose de demonstração no ar)
cd e2e && npm ci && npx playwright install chromium
npx playwright test --project=chromium
npm run prints          # regera os prints do README em docs/imagens
```

Para rodar o backend fora do Docker contra a infraestrutura do compose:
`docker compose up -d postgres kafka` e `KAFKA_BOOTSTRAP_SERVERS=localhost:9094 ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev,demo`.

Para ver a rotina diária agir na hora (perfil `dev`): `POST /api/v1/dev/rotina-diaria` com o token de um admin.

## Estrutura

```
├── backend/            Spring Boot (com.locgym.<modulo>/{dominio,aplicacao,infraestrutura,web})
├── frontend/           Angular (core/, layout/, componentes/, paginas/)
├── e2e/                Playwright (fluxos principais e prints)
├── deploy/             Caddyfile (HTTPS da demo pública)
├── docker-compose.prod.yml  sobreposição de produção
├── docs/               documentação técnica (01–09), imagens e planejamento
├── docker-compose.yml
└── .github/workflows/  CI
```

## Documentação

1. [Visão geral](docs/01-visao-geral.md)
2. [Requisitos funcionais](docs/02-requisitos-funcionais.md)
3. [Requisitos não funcionais](docs/03-requisitos-nao-funcionais.md)
4. [Modelo de dados](docs/04-modelo-de-dados.md)
5. [Arquitetura](docs/05-arquitetura.md)
6. [API](docs/06-api.md)
7. [Eventos](docs/07-eventos.md)
8. [Roadmap](docs/08-roadmap.md)
9. [Decisões técnicas](docs/09-decisoes-tecnicas.md)
10. [Deploy da demonstração pública](docs/10-deploy.md)
