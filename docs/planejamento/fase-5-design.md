# LocGym — Fase 5 (Portal e relatórios) — Design

Data: 2026-11-24
Status: aprovado pelo usuário em 2026-11-30 ("ok"; execução autônoma das Fases 5 e 6 autorizada)
Base: [design geral aprovado](design.md) (§1 sucesso, §5.8 frontend, §5.9 testes, §5.10 perfil `demo`), designs das fases [2](fase-2-design.md), [3](fase-3-design.md) e [4](fase-4-design.md), e [especificação](especificacao.md) (§12 portal, §13 painel, §14 relatórios, §22 roadmap).

## 1. Intenção

Fechar o MVP. Hoje o aluno só vê "Meus dados" e "Meu QR Code", o painel admin abre direto na lista de alunos e um `docker compose up` sobe um sistema **vazio**. Nesta fase:

- o aluno passa a ver, no celular, tudo o que a especificação promete: matrícula, plano, vencimento, situação financeira, cobranças, grade de horários, QR Code e histórico de frequência;
- o admin ganha um **Dashboard** com os indicadores do dia a dia e uma tela de **Relatórios** com os números da §14 da especificação, filtrados por período;
- o compose sobe com **dados de demonstração** e logins prontos no README.

Para o portfólio, o destaque é o **primeiro contato do avaliador**: ele clona o repositório, roda um comando, entra com um login do README e encontra uma academia "viva", com alunos em dia e atrasados, aulas com presença e gráficos com dados. Isso cumpre o critério de sucesso do [design geral §1](design.md).

## 2. Objetivos, não-objetivos, anti-objetivos

**Objetivos**
- Portal do aluno completo e responsivo (mobile-first): Início, Meu plano, Pagamentos, Horários, Frequência, Meu QR Code (já existe) e Meus dados (já existe).
- Dashboard admin (passa a ser a página inicial do painel) com indicadores e frequência dos últimos 30 dias.
- Tela de Relatórios com quatro abas: Alunos, Matrículas, Financeiro e Frequência (por período, aluno, horário e professor).
- Dados de demonstração carregados automaticamente pelo compose, de forma idempotente.
- README "de vitrine": prints das telas, diagrama, como rodar e credenciais de demo.
- Uma suíte E2E pequena com Playwright, cobrindo os fluxos prometidos no [design geral §5.9](design.md) (ver §11).

**Não-objetivos (ficam para depois)**
- Exportar relatórios (CSV/PDF), relatórios avançados, comparativos entre academias (Fase 6).
- Notificações e WhatsApp (Fase 6, conforme o [roadmap](../08-roadmap.md)).
- O aluno editar os próprios dados, pagar pelo portal ou escolher a academia de um vínculo inativo.
- Tabelas de agregação, cache ou visões materializadas para relatórios. O volume do MVP não justifica isso.
- Demo pública online (Fase 6).

**Anti-objetivos (seria uma falha mesmo "funcionando")**
- Um relatório ou indicador contar dados de outra academia.
- O portal mostrar dados de outro aluno. Os endpoints `/eu/*` **nunca** recebem id de aluno, só usam o usuário logado.
- Dashboard e telas de lista discordarem. Exemplo: "Inadimplentes: 7" no dashboard e 6 linhas na tela Inadimplência. Cada número usa a **mesma definição** da tela correspondente (§6.1).
- A carga de demonstração rodar fora do compose (testes, produção) ou duplicar dados ao reiniciar.
- Dados de demo "velhos": datas fixas que, um mês depois, deixam todas as matrículas vencidas e o gráfico vazio.

## 3. Abordagens consideradas

**Como calcular os relatórios**

| Abordagem | Troca | Decisão |
|---|---|---|
| **A) Módulo `relatorio` com consultas SQL de leitura** (agregações com `GROUP BY`) sobre as tabelas dos outros módulos, sob o mesmo RLS | Uma consulta por número; rápido e simples de defender. Abre uma exceção à regra "módulos só se falam por API pública", limitada a **leitura**, com ADR. A Fase 4 já tem precedente: a listagem de check-ins filtra por `aula`. | **Minha escolha** |
| B) Cada módulo expõe contagens na sua API pública e `relatorio` só compõe | Fronteiras mais puras, mas frequência por professor ou horário cruza `checkin` × `aula` de qualquer jeito. Multiplica interfaces em 5 módulos para devolver números. | Descartada |
| C) Projeções alimentadas pelos eventos Kafka (tabelas de leitura) | Mostra Kafka "de verdade", mas traz consistência eventual nos números, reprocessamento para a carga de demo e mais código. É o over-engineering que o [design geral](design.md) chama de anti-objetivo. | Descartada (candidata à Fase 6) |

**Como gerar os dados de demonstração**

| Abordagem | Troca | Decisão |
|---|---|---|
| **A) Script SQL com datas relativas a `current_date`**, executado por um componente Java no perfil `demo`, academia por academia (com `app.academia_id` definido para passar no RLS) | Determinístico, rápido e legível. As datas "andam" com o calendário, então a demo nunca envelhece. Não passa pelas regras de domínio, por isso um teste de integração valida a carga pela API (§11). Não gera eventos no outbox, o que é aceitável para uma demo. | **Minha escolha** |
| B) Componente Java chamando os serviços de aplicação | Respeita as regras automaticamente, mas o domínio impede justamente o que a demo precisa: presença com mais de 30 dias, cobranças atrasadas "no passado" e matrículas vencidas exigiriam simular a passagem do tempo. | Descartada |

**Como desenhar os gráficos**: SVG e CSS próprios, num componente `grafico-barras`, **sem biblioteca**. Três motivos: só precisamos de barras (série por dia e rankings); Chart.js e similares usam canvas, que o jsdom dos testes não tem (o mesmo problema do QR na Fase 4); e evita outro aviso de CommonJS no build. *(Minha escolha.)*

## 4. Módulos e dependências

- **Novo módulo `relatorio`** (`com.locgym.relatorio`), sem domínio: `aplicacao` (serviço e validação de período), `infraestrutura` (consultas `NamedParameterJdbcTemplate`) e `web`. Não é dependência de ninguém e não depende de módulo nenhum em Java, só das tabelas (ADR). `ApplicationModules.verify()` e as regras ArchUnit continuam valendo.
- **Endpoints do portal** (`/api/v1/eu/...`): cada um fica no módulo dono do dado, como `/eu/aluno` e `/eu/qr-checkin` hoje:
  - `matricula`: `/eu/matriculas`;
  - `pagamento`: `/eu/cobrancas`;
  - `agenda`: `/eu/horarios`;
  - `frequencia`: `/eu/checkins`.

  Todos descobrem o aluno com `Alunos.idDoUsuario(usuarioAtual)`, que já existe.
- **Carga de demonstração**: o pacote `com.locgym.demo` é ativado só com `@Profile("demo")` e lê o recurso `db/demo/carga.sql`, que fica fora de `db/migration` para o Flyway não o ver.

## 5. Modelo de dados

**Nenhuma migration nova.** Os relatórios leem as tabelas existentes. Os índices atuais cobrem as consultas por academia e data:

- `ix_checkin_academia_data`;
- `ix_aula_academia_data`;
- os índices de `pagamento` e `matricula` da V6.

Se o plano encontrar uma consulta sem índice, ele cria uma `V9` só com o índice.

## 6. Regras

### 6.1 Definições dos números (as mesmas das telas existentes)

| Indicador | Definição |
|---|---|
| Alunos ativos / inativos / cancelados | contagem por `aluno.status` (status do aluno, independente da matrícula — design geral §5.5) |
| Matrículas por status | contagem por `matricula.status` (PENDENTE, ATIVA, VENCIDA, SUSPENSA, CANCELADA). "Ativas" e "vencidas" em destaque. |
| Inadimplentes | alunos distintos com ao menos uma cobrança ATRASADO, a mesma regra da tela Inadimplência |
| Pagamentos recebidos no período | cobranças PAGO com `data_pagamento` dentro do período: quantidade e soma do `valor` |
| Pagamentos pendentes / atrasados | situação **atual**: cobranças PENDENTE / ATRASADO, quantidade e soma. Não dependem do período, porque "pendente em março" não é um estado que o sistema guarda. |
| Frequência | só check-ins com status ATIVO; CORRIGIDO e EXCLUIDO nunca entram |
| Pontualidade | % de PONTUAL entre os check-ins **com aula**; os livres não entram no denominador |

Abonos não entram nos recebidos: viram cobrança CANCELADA, e a tela de cobranças já os mostra assim.

### 6.2 Período

- Parâmetros `de` e `ate` são datas de negócio (America/Sao_Paulo), ambos inclusivos.
- Padrão: os últimos 30 dias, de `hoje − 29` até `hoje`.
- Para recebidos, o padrão é o **mês corrente**.
- `de > ate` ou intervalo maior que 366 dias retorna 400 `PERIODO_INVALIDO` (`RequisicaoInvalidaException`).
- Datas futuras são aceitas e simplesmente não têm dados.

### 6.3 Frequência agrupada

- **Por dia:** um ponto por data do período, **incluindo os dias sem check-in (valor 0)**, para o gráfico não "pular" dias. Mostra o total e quantos foram livres.
- **Por aluno:** total, quantos com aula, pontuais e último check-in. Ordenada por total decrescente e depois por nome. Paginada (`pagina`/`tamanho`, como no resto da API).
- **Por horário:** agrupa por `aula.horario_id`. Usa **os dados copiados na aula** (dia, início, fim e tipo da ocorrência mais recente no período), porque o horário pode ter mudado depois. Mostra número de aulas realizadas, total de presenças, média por aula e % de pontualidade. Os check-ins livres aparecem numa linha própria, "Sem aula (livre)".
- **Por professor:** agrupa por `aula.professor_id` (o professor **da aula**, não o atual do horário), com o nome atual do professor. Mesmas colunas. Os livres não entram, porque não têm professor.

### 6.4 Portal do aluno

- Sem vínculo ALUNO na academia ativa: 403. Isso já é o comportamento do perfil.
- **Aluno com status INATIVO ou CANCELADO continua podendo entrar e consultar** (histórico, cobranças em aberto). Só o QR mostra a mensagem de bloqueio que já existe. *(Minha escolha: esconder as cobranças atrasadas de quem saiu não ajuda ninguém.)*
- Situação financeira, nesta ordem de precedência:
  - **ATRASADO** se há cobrança ATRASADO, com o vencimento mais antigo e os dias de atraso, o mesmo cálculo do alerta da recepção;
  - senão **PENDENTE** se há cobrança PENDENTE vencendo em até 7 dias;
  - senão **EM_DIA**.

  A próxima cobrança em aberto vem junto. *(O limite de 7 dias é minha escolha.)*
- "Vencimento" no portal é `matricula.vigente_ate` (primeiro dia não coberto), o mesmo vencimento que o painel admin já exibe. Valor e periodicidade vêm da **cópia guardada na matrícula**, não do plano atual (que pode ter mudado).
- Matrícula vigente: a mesma regra de `Matriculas.vigenteDoAluno` (só pode haver uma não cancelada por aluno). As CANCELADAS aparecem numa lista "Histórico".

## 7. API (Problem Details; datas `yyyy-MM-dd`, horas `HH:mm`, paginação `pagina`/`tamanho` 0-based)

**Portal (perfil ALUNO, academia ativa; o aluno é sempre o do usuário logado)**

| Método e rota | Resposta |
|---|---|
| `GET /api/v1/eu/matriculas` | `{ vigente: {id, status, dataInicio, vigenteAte, planoNome, valor, periodicidade, suspensaDesde} \| null, anteriores: [{id, status, dataInicio, vigenteAte, planoNome, motivo}] }` |
| `GET /api/v1/eu/cobrancas?pagina&tamanho` | `{ situacao: {tipo: EM_DIA\|PENDENTE\|ATRASADO, vencimentoMaisAntigo, diasDeAtraso, proxima: {vencimento, valor} \| null}, itens: [{id, vencimento, periodoInicio, periodoFim, valor, status, dataPagamento, forma}], total }`. Mais recentes primeiro. |
| `GET /api/v1/eu/horarios` | grade ATIVA da academia: `[{diaSemana, inicio, fim, tipo, professorNome}]`, ordenada por dia e início |
| `GET /api/v1/eu/checkins?de&ate&pagina&tamanho` | check-ins ATIVOS do aluno: `[{data, hora, tipo, aulaInicio, professorNome, origem, pontualidade}]` (livre = campos da aula nulos), mais `resumo: {total, pontuais, comAula}` do período |

**Relatórios (perfil ADMIN)**

| Método e rota | Resposta |
|---|---|
| `GET /api/v1/relatorios/indicadores` | situação de hoje para o dashboard: `{alunos: {ativos, inativos, cancelados}, matriculas: {PENDENTE…CANCELADA}, inadimplentes, cobrancas: {pendentes: {qtd, valor}, atrasadas: {qtd, valor}}, recebidosNoMes: {qtd, valor}, checkinsHoje, frequencia30Dias: [{data, total}]}` |
| `GET /api/v1/relatorios/financeiro?de&ate` | `{recebidos: {qtd, valor, porForma: [{forma, qtd, valor}], porDia: [{data, valor}]}, pendentes, atrasadas}` |
| `GET /api/v1/relatorios/frequencia?de&ate&agrupar=dia\|aluno\|horario\|professor&pagina&tamanho` | linhas conforme a §6.3, mais `resumo: {total, livres, pontualidadePct}`. A paginação só vale para `aluno`. |

Os números de alunos e matrículas da aba Relatórios vêm de `indicadores`, porque não dependem de período. Valores monetários são `number` com 2 casas, como nas cobranças.

## 8. Eventos e auditoria

- Nenhum evento novo: tudo nesta fase é leitura.
- Nenhuma ação auditada nova.
- A carga de demo não grava outbox nem auditoria (ADR).

## 9. Dados de demonstração

- **Ativação:** perfil Spring `demo`. O `docker-compose.yml` passa a usar `SPRING_PROFILES_ACTIVE: ${LOCGYM_PERFIS:-dev,demo}`, que ativa a demo por padrão. Para subir vazio: `LOCGYM_PERFIS=dev docker compose up`, documentado no README e no `.env.example`. Usuários da demo têm `deve_trocar_senha = false`.
- **Disparo:** `ApplicationReadyEvent`, numa transação.
  - Antes de carregar, o componente verifica se a academia de demo (UUID fixo) já existe; se existir, não faz nada. Isso torna a carga **idempotente** em reinícios.
  - O script define `set local app.academia_id` antes de cada bloco de academia, porque o RLS é FORCE.
- **Conteúdo** (nomes fictícios, sem marcas reais):
  - **Academia "Tatame Norte"**: o grosso dos dados.
    - 4 professores (1 inativo) e 3 planos (mensal, trimestral, anual).
    - ~30 alunos: maioria ATIVOS, alguns INATIVOS, 1 CANCELADO.
    - Matrículas em todos os status.
    - Cobranças pagas (formas variadas) nos últimos 3 meses, pendentes, ~5 alunos atrasados (alguns dentro da carência, outros com matrícula já VENCIDA) e um abono.
    - ~12 horários semanais.
    - **60 dias** de check-ins: maioria com aula, alguns livres, pontuais e atrasados, um corrigido e um excluído.
  - **Academia "Equipe Litoral"**: pequena, com poucos alunos. Serve para **mostrar o isolamento**.
- **Datas:** todas relativas a `current_date`. A carga de hoje e a de daqui a um mês têm o mesmo "formato".
- **Horas de check-in:** coerentes com a grade e com a tolerância de 10 min, para a pontualidade bater com a regra.
- **Logins** (senha única `demo1234`, sem troca obrigatória):

  | E-mail | Vínculo | Para que serve |
  |---|---|---|
  | `admin@tatame.example` | ADMIN da Tatame Norte | painel completo |
  | `aluno@tatame.example` | ALUNO em dia, com QR utilizável | portal |
  | `atrasado@tatame.example` | ALUNO inadimplente na carência | alerta na recepção |
  | `multi@demo.example` | ADMIN da Equipe Litoral e ALUNO da Tatame Norte | seletor de academia e vínculos |

- **Valor de demonstração, não de produção:** o perfil `demo` nunca é ativado nos testes. O README avisa que as senhas são públicas.

## 10. Frontend

**Portal do aluno** (`/aluno`):
- **Navegação:** barra inferior no celular e abas no desktop. Itens: Início · Plano · Pagamentos · Horários · Frequência · QR Code. "Meus dados" vai para o menu do avatar.
- **Rota padrão:** `/aluno/inicio`.

```
┌─────────────────────────────┐
│ Olá, Ana            [avatar]│
│ ┌─────────────────────────┐ │
│ │ Plano Mensal · ATIVA    │ │
│ │ Próx. vencimento 10/12  │ │
│ │ ● Em dia                │ │  (ou ● Atrasado há 4 dias — R$ 180,00)
│ └─────────────────────────┘ │
│ ┌──────────┐ ┌────────────┐ │
│ │ 12 treinos│ │ Próx. aula │ │
│ │ em 30 dias│ │ Ter 19:00  │ │
│ └──────────┘ └────────────┘ │
│ [   Mostrar meu QR Code   ] │
├─────────────────────────────┤
│ Início Plano Pag. Hor. Freq.│
└─────────────────────────────┘
```

- **Plano:** matrícula vigente e histórico.
- **Pagamentos:** situação e lista de cobranças com chips de status.
- **Horários:** grade por dia da semana, com o dia de hoje em destaque.
- **Frequência:** filtro de período, resumo e lista.
- **"Próxima aula"** é calculada no frontend a partir de `/eu/horarios` e de `agoraEmSaoPaulo()`.

**Painel admin:**
- **Dashboard** (`/admin/dashboard`, a nova rota padrão de `/admin`):
  - cartões de alunos ativos, matrículas ativas e vencidas, inadimplentes (com link para Inadimplência), recebidos no mês, pendentes e atrasados (com link para Cobranças) e check-ins hoje;
  - gráfico de barras "Frequência — últimos 30 dias".
- **Relatórios** (`/admin/relatorios`): filtro de período no topo e quatro abas (`mat-tab-group`).
  - **Alunos** e **Matrículas**: barras horizontais por status.
  - **Financeiro**: cartões, barras por dia e tabela por forma.
  - **Frequência**: série por dia e três tabelas (por aluno, paginada; por horário; por professor).
- **Menu admin:** Dashboard no topo e Relatórios depois de Frequência.

**Componentes:**
- `grafico-barras`: SVG, vertical e horizontal, com rótulos e `aria-label` por barra e tabela de dados acessível escondida visualmente;
- `cartao-indicador`.

Moeda em `pt-BR`, como nas cobranças.

## 11. Testes

**Backend, integração (Testcontainers):**
- Um IT por endpoint novo:
  - `/eu/*`: só dados do próprio aluno; outro aluno da mesma academia não aparece; perfil ADMIN sem vínculo de aluno recebe 403.
  - `indicadores`, `financeiro` e `frequencia`: valores conferidos com um cenário montado à mão. Inclui dias zerados, CORRIGIDO e EXCLUIDO fora da conta, livre na linha própria, professor da aula ≠ professor atual do horário, e período inválido retornando 400.
- **RlsIT:** os relatórios da academia A não contam nada da B.
- **CargaDemoIT** (o único teste que ativa o perfil `demo`):
  - a carga roda sem erro e uma segunda execução não muda nada;
  - os números de `indicadores` batem com o esperado;
  - `aluno@tatame.example` gera um QR e faz check-in pela API;
  - a tela de inadimplência lista o atrasado.

**Frontend:**
- testes de cada página nova;
- `grafico-barras`: alturas proporcionais, zero e lista vazia;
- cálculo da "próxima aula", incluindo virada de semana.

**E2E (Playwright):**
- Uma pasta `e2e/` na raiz, rodando contra o compose com o perfil `demo`.
- Fluxos:
  1. login admin → dashboard com números;
  2. matricular um aluno;
  3. registrar um pagamento;
  4. aluno abre o QR → recepção cola o código → check-in registrado.
- **CI:** um job novo, "E2E", que sobe o compose, espera o health e roda os testes.

## 12. Documentação

**README:**
- pitch;
- prints de Dashboard, Relatórios, Recepção e portal no celular (em `docs/imagens/`);
- diagrama de arquitetura em Mermaid;
- "Como rodar", com a tabela de logins de demo e o aviso de senhas públicas;
- como subir sem demo;
- link para `docs/`.

**`docs/`:**
- 02: RF10, RF11 e RF12 ✅;
- 05: módulo `relatorio`;
- 06: novos endpoints;
- 08: Fase 5 concluída;
- 09: três ADRs:
  - relatórios por SQL de leitura entre módulos;
  - carga de demo por SQL com datas relativas;
  - gráficos em SVG sem biblioteca.

## 13. Deixado para o construtor

- Nomes exatos de DTOs e classes, organização interna das consultas SQL e estilos visuais.
- Quantidade exata de registros da demo (dentro das faixas da §9).
- Ordem das colunas nas tabelas de relatório.
- Formato dos prints (PNG, largura).

## 14. Decisões minhas (revisáveis)

1. Relatórios por **SQL de leitura** num módulo `relatorio` (§3), com ADR.
2. Carga de demo por **script SQL com datas relativas**, ativa por padrão no compose (§3, §9).
3. Gráficos em **SVG próprio**, sem biblioteca.
4. Pendentes e atrasados são **situação atual**; só "recebidos" depende do período.
5. Aluno INATIVO ou CANCELADO **continua acessando o portal** (só o QR bloqueia).
6. Situação "PENDENTE" no portal quando há cobrança vencendo em **até 7 dias**.
7. Frequência por horário e por professor usa os **dados copiados na aula**; os livres têm linha própria só no relatório por horário.
8. Dashboard vira a **página inicial do painel**; "Início" vira a do portal.
9. **E2E com Playwright entra nesta fase** (estava prometido no design geral §5.9), num job de CI separado. É o item que mais pesa no tamanho da fase; se preferir, vai para a Fase 6.
10. As pendências menores da Fase 4 (requisição do QR não cancelada ao sair da tela, token em branco com 400 genérico, `aulas-abertas` aceitando data sem hora, WARN do Hibernate no 409 duplicado, corrida ao excluir horário, falta de `switchMap` no diálogo de presença) **não entram** nesta fase, para não misturar escopo. Ficam listadas para uma rodada de acabamento.
