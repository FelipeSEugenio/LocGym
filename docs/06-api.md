# 06 — API

## Convenções

- REST sob **`/api/v1`**, JSON, nomes de recursos em português.
- **Autenticação:** `Authorization: Bearer <access token>` (JWT RS256, 15 min). O refresh token (7 dias) vive no cookie `locgym_refresh` — `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth` — e nunca é lido pelo JavaScript.
- **Contexto de tenant:** toda rota de academia exige os headers **`X-Academia-Id`** (uuid) e **`X-Perfil`** (`ADMIN` ou `ALUNO`). O backend confere o vínculo no banco a cada requisição.
- **Erros em Problem Details (RFC 7807)**, `Content-Type: application/problem+json`, com `codigo` estável nos erros de regra:
  ```json
  { "title": "Operação não permitida", "status": 409, "detail": "CPF já cadastrado nesta academia", "codigo": "CPF_JA_CADASTRADO" }
  ```
  Validação → `400` com `erros: [{ campo, mensagem }]`. Erro inesperado → `500` sem detalhes internos.
- Listagens paginadas: `pagina` (começa em 0), `tamanho` (padrão 20, máximo 100) → `{ itens, pagina, tamanho, total }`.
- Datas ISO-8601; CPF, CNPJ e CEP aceitam máscara na entrada e são devolvidos só com dígitos.
- Documentação interativa: **`/swagger-ui.html`** (OpenAPI em `/v3/api-docs`).

### Status HTTP e códigos

| Situação | Status | `codigo` |
|---|---|---|
| Sem token / token inválido / credenciais inválidas | 401 | — |
| Senha inicial ainda não trocada | 403 | `TROCA_DE_SENHA_OBRIGATORIA` |
| Headers de contexto ausentes ou inválidos | 400 | `CONTEXTO_AUSENTE` |
| Sem vínculo com a academia nesse perfil (inclui aluno cancelado e admin removido) | 403 | `SEM_VINCULO` |
| Perfil sem permissão para a rota (ex.: aluno em rota de admin) | 403 | — |
| Escrita em academia inativa | 409 | `ACADEMIA_INATIVA` |
| Recurso inexistente **ou de outra academia** (indistinguíveis) | 404 | — |
| Regras: `EMAIL_JA_CADASTRADO`, `CNPJ_JA_CADASTRADO`, `JA_E_ADMINISTRADOR`, `ULTIMO_ADMINISTRADOR`, `PLANO_JA_EXISTE`, `CPF_JA_CADASTRADO`, `ALUNO_JA_CADASTRADO` | 409 | o próprio |

## Autenticação e sessão (sem contexto)

| Método | Caminho | Descrição |
|---|---|---|
| POST | `/api/v1/auth/cadastro-administrador` | Público. `{nome, email, senha, academia{nome, cnpj, endereco, cidade, estado, cep, telefone, email}}` → 201 com a sessão e o cookie. |
| POST | `/api/v1/auth/login` | Público. `{email, senha}` → sessão `{accessToken, expiraEm, usuario{id, nome, email, deveTrocarSenha}, vinculos[{academiaId, academiaNome, academiaStatus, perfil}]}` + cookie. Credenciais inválidas → 401 genérico. |
| POST | `/api/v1/auth/refresh` | Público (usa o cookie). Rotaciona o refresh e devolve nova sessão. Reuso de token já usado: tolerado por 10 s; depois, revoga a sessão inteira (401). |
| POST | `/api/v1/auth/logout` | Revoga a sessão e apaga o cookie (204). |
| POST | `/api/v1/auth/trocar-senha` | `{senhaAtual, novaSenha}` → nova sessão (e novo cookie) com `deveTrocarSenha: false`. **Todas as outras sessões do usuário são revogadas** — quem conhecia a senha antiga, inclusive a inicial, perde o acesso. |
| GET | `/api/v1/eu/vinculos` | "Minhas academias": vínculos atuais do usuário. |
| POST | `/api/v1/academias` | Qualquer usuário autenticado cria uma academia e vira administrador dela (201). |

## Rotas de administrador (`X-Perfil: ADMIN`)

| Método | Caminho | Descrição |
|---|---|---|
| GET / PUT | `/api/v1/academia` | Dados da academia ativa, incluindo `diasAntecedenciaCobranca` (1–30) e `diasCarencia` (0–60) — opcionais no PUT (ausentes = mantém). Mudança dos parâmetros é auditada. |
| PATCH | `/api/v1/academia/status` | `{status: ATIVA \| INATIVA}` — única escrita aceita com a academia inativa. Auditado. |
| GET | `/api/v1/administradores` | Lista `{usuarioId, nome, email}` (nome informado no convite). |
| POST | `/api/v1/administradores` | `{nome, email, senhaInicial}` → 201. Mesma resposta para e-mail novo ou existente (conta existente mantém a senha). Auditado. |
| DELETE | `/api/v1/administradores/{usuarioId}` | 204; nunca o último (409). Vale na hora para o removido. Auditado. |
| GET | `/api/v1/alunos?busca=&status=&pagina=&tamanho=` | Busca por nome, e-mail ou CPF. |
| POST | `/api/v1/alunos` | `{nome, email, cpf, telefone, dataNascimento, endereco, cidade, estado, cep, senhaInicial}` → 201. E-mail existente é ligado sem revelar. |
| GET / PUT | `/api/v1/alunos/{id}` | PUT não altera o e-mail de login. |
| PATCH | `/api/v1/alunos/{id}/status` | `{status: ATIVO \| INATIVO \| CANCELADO}`. Auditado. |
| GET | `/api/v1/professores?busca=&status=&pagina=&tamanho=` | Busca por nome ou e-mail. |
| POST / GET / PUT | `/api/v1/professores[/{id}]` | Só o nome é obrigatório. |
| PATCH | `/api/v1/professores/{id}/status` | `{status: ATIVO \| INATIVO}`. Auditado. |
| GET | `/api/v1/planos?status=` | Lista completa, ordenada por nome. |
| POST / GET / PUT | `/api/v1/planos[/{id}]` | `{nome, descricao, valor, periodicidade: MENSAL \| TRIMESTRAL \| SEMESTRAL \| ANUAL}`. Sem exclusão (405). |
| PATCH | `/api/v1/planos/{id}/status` | `{status: ATIVO \| INATIVO}`. Auditado. |
| GET | `/api/v1/matriculas?status=&busca=&pagina=&tamanho=` | Lista com nome do aluno e do plano; busca por nome do aluno (`%` e `_` são literais). |
| POST | `/api/v1/matriculas` | `{alunoId, planoId, dataInicio, valor?}` → 201 com o detalhe. 409 `ALUNO_NAO_ATIVO`, `PLANO_NAO_ATIVO`, `MATRICULA_JA_EXISTE`; 400 se `dataInicio` fora de hoje ± 30 dias. Auditado. |
| GET | `/api/v1/matriculas/{id}` | Detalhe: aluno, plano, valor, vigência, status, motivo, `inadimplente`, períodos e cobranças. |
| GET | `/api/v1/alunos/{id}/matricula` | Matrícula não cancelada do aluno (404 se não houver). |
| POST | `/api/v1/matriculas/{id}/renovar` | Gera já a cobrança do próximo período. 409 `MATRICULA_NAO_ATIVA`, `COBRANCA_EM_ABERTO`. Auditado. |
| POST | `/api/v1/matriculas/{id}/suspender` | `{motivo}` — só de ATIVA (409 `MATRICULA_NAO_ATIVA`). Auditado. |
| POST | `/api/v1/matriculas/{id}/reativar` | Datas após a suspensão andam os dias suspensos. 409 `MATRICULA_NAO_SUSPENSA`. Auditado. |
| POST | `/api/v1/matriculas/{id}/cancelar` | `{motivo}` — pendentes canceladas, atrasadas preservadas. 409 `MATRICULA_JA_CANCELADA`. Auditado. |
| POST | `/api/v1/matriculas/{id}/abonar` | `{ateCobrancaId, motivo}` — abona em ordem até a cobrança indicada. Auditado (uma linha). |
| GET | `/api/v1/cobrancas?status=&vencimentoDe=&vencimentoAte=&alunoId=&pagina=&tamanho=` | Ordenada por vencimento, com `alunoNome`. |
| POST | `/api/v1/cobrancas/{id}/pagamento` | `{dataPagamento, forma, observacoes?}` — valor integral; data não futura. 409 `QUITAR_MAIS_ANTIGA_PRIMEIRO`, `COBRANCA_NAO_EM_ABERTO`, `CONFLITO_DE_ATUALIZACAO`. Auditado. |
| POST | `/api/v1/cobrancas/{id}/cancelar` | `{motivo}` — abono: concede o período sem contar como recebido. Auditado. |
| GET | `/api/v1/inadimplencia?busca=&pagina=&tamanho=` | Por aluno: total e quantidade em atraso, vencimento mais antigo, dias de atraso, matrícula atual. |
| POST | `/api/v1/dev/rotina-diaria` | **Só no perfil `dev`:** executa a rotina diária agora (data real). |
| GET | `/api/v1/horarios?diaSemana=&status=` | Grade completa (sem paginação), com `professorNome`; horas `HH:mm`. |
| POST / GET / PUT / DELETE | `/api/v1/horarios[/{id}]` | `{professorId, diaSemana (1–7), inicio, fim, tipo, status?}`. 409 `PROFESSOR_INATIVO`; DELETE 409 `HORARIO_COM_AULAS`. Auditado. |
| GET | `/api/v1/recepcao/aulas-abertas?data=&hora=` | Aulas abertas agora (São Paulo) ou no momento informado. |
| POST | `/api/v1/checkins/qr` | `{token, horarioId?}` → 201 `{checkinId, aluno, aula, livre, pontualidade, alerta}`. 400 `QR_INVALIDO`, `QR_EXPIRADO`, `QR_DE_OUTRA_ACADEMIA`; 409 `ALUNO_INATIVO`, `SEM_MATRICULA`, `MATRICULA_NAO_ATIVA` (+`status`), `MATRICULA_NAO_INICIADA` (+`dataInicio`), `AULA_AMBIGUA` (+`aulas`), `AULA_NAO_ABERTA`, `CHECKIN_DUPLICADO`. |
| POST | `/api/v1/checkins` | Presença manual `{alunoId, data, hora, horarioId?}` — mesmas regras; data até 30 dias para trás, nunca no futuro. Auditado. |
| GET | `/api/v1/checkins?alunoId=&horarioId=&de=&ate=&status=&pagina=&tamanho=` | Histórico; padrão últimos 30 dias, só ATIVOS, mais recentes primeiro. |
| POST | `/api/v1/checkins/{id}/corrigir` | `{data, hora, horarioId?, motivo}` → 201 com o novo registro. 409 `CHECKIN_NAO_ATIVO`, `CHECKIN_FORA_DO_PRAZO`, `CHECKIN_DUPLICADO`. Auditado. |
| POST | `/api/v1/checkins/{id}/excluir` | `{motivo}` → 204. 409 `CHECKIN_NAO_ATIVO`, `CHECKIN_FORA_DO_PRAZO`. Auditado. |

### Relatórios (Fase 5)

| Método | Caminho | Descrição |
|---|---|---|
| GET | `/api/v1/relatorios/indicadores` | Situação de hoje: alunos por status, matrículas por status, inadimplentes, cobranças pendentes e atrasadas, recebido no mês, check-ins hoje e a série dos últimos 30 dias. |
| GET | `/api/v1/relatorios/financeiro?de&ate` | Recebidos no período (padrão: mês corrente), por forma e por dia, com os dias sem recebimento em zero; pendentes e atrasadas são a situação atual. |
| GET | `/api/v1/relatorios/frequencia?agrupar=dia\|aluno\|horario\|professor&de&ate&pagina&tamanho` | Só check-ins ATIVOS (padrão: últimos 30 dias). Por horário e por professor usam a cópia guardada na aula; os livres têm linha própria no agrupamento por horário. Paginação só em `aluno`. |

Período: `de` e `ate` inclusivos, até 366 dias; fora disso, 400 `PERIODO_INVALIDO`. Agrupamento desconhecido: 400 `AGRUPAMENTO_INVALIDO`.

### Fase 6

| Método | Caminho | Descrição |
|---|---|---|
| GET | `/api/v1/notificacoes?status&tipo&canal&pagina&tamanho` | Avisos da academia (todos os canais), com nome do aluno e telefone mascarado. |
| POST | `/api/v1/notificacoes/{id}/reenviar` | FALHOU volta a PENDENTE (409 `NOTIFICACAO_NAO_FALHOU` caso contrário). Auditado. |
| PUT | `/api/v1/academia` | Aceita também `notificacoesWhatsapp` (nulo mantém). |
| GET | `/api/v1/relatorios/evasao?dias` | Alunos sem treinar há `dias` (1–180, padrão 14; senão 400 `DIAS_INVALIDO`). |
| GET | `/api/v1/relatorios/mensal` | Últimos 12 meses: recebidos, check-ins, novas matrículas e cancelamentos. |
| GET | `/api/v1/relatorios/frequencia.csv?agrupar&de&ate`, `/api/v1/relatorios/recebimentos.csv?de&ate` | CSV (UTF-8 com BOM, `;`, vírgula decimal) como anexo. |

## Webhooks (públicos, assinados)

| Método | Caminho | Descrição |
|---|---|---|
| POST | `/api/v1/webhooks/pagamentos/simulado` | Corpo `{idExterno, status, pagoEm}` com `X-Assinatura: sha256=<hex HMAC-SHA256 do corpo>` (segredo `GATEWAY_SEGREDO_WEBHOOK`). Assinatura inválida → 401; id desconhecido → 404; senão 200 com `resultado`: `CONFIRMADO`, `JA_PROCESSADO`, `COBRANCA_JA_QUITADA`, `EXPIRADO` ou `IGNORADO`. |

## Rotas do aluno (`X-Perfil: ALUNO`)

| Método | Caminho | Descrição |
|---|---|---|
| GET | `/api/v1/eu/aluno` | "Meus dados" na academia ativa (somente leitura). Aluno INATIVO consulta; CANCELADO perde o acesso. |
| GET | `/api/v1/eu/qr-checkin` | `{token, expiraEm}` — token do QR de check-in (válido por 60 s; o portal renova a cada 30 s). |
| GET | `/api/v1/eu/matriculas` | `{vigente, anteriores}`: a matrícula não cancelada (plano, valor e periodicidade da matrícula, `vigenteAte` = vencimento) e as canceladas. |
| GET | `/api/v1/eu/cobrancas?pagina&tamanho` | Cobranças de todas as matrículas, vencimento mais recente primeiro, e `situacao`: `ATRASADO` (vencimento mais antigo e dias de atraso), `PENDENTE` (vence em até 7 dias) ou `EM_DIA`, com a próxima em aberto. |
| GET | `/api/v1/eu/horarios` | Grade ATIVA da academia, por dia e início. |
| GET | `/api/v1/eu/checkins?de&ate&pagina&tamanho` | Check-ins ATIVOS do aluno (padrão: últimos 30 dias) e `resumo {total, comAula, pontuais}` do período. |

| GET | `/api/v1/eu/avisos?pagina&tamanho` | Avisos IN_APP do aluno, mais recentes primeiro, com `naoLidos`. |
| POST | `/api/v1/eu/avisos/lidos` | Marca todos como lidos: `{marcados}`. |
| POST | `/api/v1/eu/cobrancas/{id}/pix` | 201 `{idExterno, copiaECola, valor, expiraEm, simulavel}`. Só a cobrança em aberto mais antiga da matrícula (409 `COBRANCA_FORA_DE_ORDEM` / `COBRANCA_NAO_ABERTA`); de outro aluno → 404. |
| POST | `/api/v1/eu/pix/{idExterno}/simular-pagamento` | Só nos perfis `dev`/`demo`: simula a confirmação do provedor do próprio PIX. |

Nenhuma rota `/eu/*` recebe id de aluno: o aluno é sempre o do usuário logado na academia do contexto.

## Operacionais

| Método | Caminho | Descrição |
|---|---|---|
| GET | `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` | Liveness: só o processo. Readiness: banco; **não** o Kafka. |
| GET | `/actuator/prometheus` | Métricas. |
| GET | `/v3/api-docs`, `/swagger-ui.html` | OpenAPI. |
