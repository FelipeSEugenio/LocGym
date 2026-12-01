# Relatório — Fases 5 e 6 (execução autônoma)

Data: 2026-11-30. Escrito para o dono do projeto, que autorizou a execução das Fases 5 e 6 sem acompanhar e pediu um relatório explicando as escolhas.

## 1. Situação em uma linha

As duas fases estão implementadas, testadas e revisadas, cada uma num PR **aberto e sem merge**, como pede a regra do projeto:

| Fase | PR | Branch | Base |
|---|---|---|---|
| 5 — Portal e relatórios | #5 | `fase-5-portal-relatorios` | `main` |
| 6 — Evolução | #6 | `fase-6-evolucao` | `fase-5-portal-relatorios` (empilhado) |

**Ordem de merge:** primeiro o #5; depois o GitHub troca a base do #6 para `main` automaticamente e o #6 pode entrar.

## 2. O que foi entregue

### Fase 5 — Portal e relatórios
- **Portal do aluno no celular:** Início (plano, vencimento, situação financeira, treinos em 30 dias, próxima aula), Plano, Pagamentos, Horários, Frequência e QR Code, com barra de navegação inferior.
- **Dashboard** como página inicial do painel, com indicadores e gráfico dos últimos 30 dias.
- **Relatórios:**
  - alunos e matrículas por status;
  - financeiro (recebidos por forma e por dia, pendentes, atrasadas);
  - frequência por dia, por aluno, por horário e por professor.
- **Dados de demonstração** carregados pelo `docker compose up`: duas academias fictícias, 37 alunos, 60 dias de presenças e 4 logins prontos com senha pública `demo1234`. As datas são relativas a hoje.
- **Testes ponta a ponta (Playwright)** num job novo do CI.
- **README de vitrine**, com prints.

### Fase 6 — Evolução
- **Avisos aos alunos:** o primeiro consumidor real do Kafka. Eventos de cobrança, pagamento, matrícula e check-in viram avisos no portal (sino com contador) e, se a academia ligar, por **WhatsApp**. O WhatsApp usa a API oficial da Meta, com novas tentativas; sem credenciais, os avisos externos vão para o log. O admin vê tudo e reenvia o que falhou.
- **Pagar com PIX:**
  - o aluno gera um PIX "copia e cola" válido (padrão do Banco Central) e o pagamento é confirmado por um webhook assinado, que quita a cobrança pelo fluxo normal;
  - o provedor é **simulado**: na demonstração há um botão "Simular pagamento".
- **Relatórios avançados:**
  - alunos em risco de evasão (sem treinar há N dias);
  - evolução dos últimos 12 meses;
  - exportação CSV que abre direto no Excel.
- **App instalável (PWA):** instala no celular pelo navegador e avisa quando há versão nova. Não guarda dados da API em cache.
- **Pronto para publicar:**
  - compose de produção com HTTPS automático (Caddy);
  - perfil `prod` que se recusa a subir sem os segredos;
  - Kafka gerenciado por variáveis;
  - reset diário da demonstração;
  - guia passo a passo em `docs/10-deploy.md`.

## 3. Decisões que tomei por você

Todas estão registradas nos designs (`fase-5-design.md` §14, `fase-6-design.md` §13) e nas ADRs 024 a 031. Todas são revisáveis.

### Escopo (as mais importantes)
1. **Fase 6 sem nada que exigisse conta, cartão ou publicação.** WhatsApp real, gateway de pagamento real e a demo online dependem de contas, domínio e custos, que são decisões suas. Deixei tudo **a uma configuração de distância**:
   - o adaptador do WhatsApp está pronto;
   - o gateway é uma porta com um provedor simulado;
   - o deploy tem compose, Caddy e guia.
2. **App mobile = PWA**, e não um app nativo. Usa o mesmo código e os mesmos testes, e é instalável sem loja de apps.
3. **Relatórios avançados escolhidos:** evasão, evolução mensal e CSV. São os mais úteis para o dono de uma academia.
4. **Testes ponta a ponta com Playwright na Fase 5:** estavam prometidos no design geral. Valeram o custo: acharam um bug real da Fase 4 (ver seção 5).

### Técnicas
- **Relatórios por SQL de leitura** num módulo próprio, sob o RLS: uma consulta por número (ADR-024).
- **Demonstração por script SQL com datas relativas,** porque as regras do domínio impedem gerar histórico pelo próprio sistema. Para provar que os dados são coerentes, o teste roda a rotina diária logo depois da carga e exige que **nada mude** (ADR-025).
- **Gráficos em SVG próprio, sem biblioteca** (ADR-026).
- **Notificações idempotentes** por índice único (evento, canal): o Kafka pode entregar o mesmo evento duas vezes sem duplicar avisos (ADR-027).
- **WhatsApp opt-in por academia,** com o log como padrão (ADR-028).
- **PIX:**
  - o webhook acha a academia por uma função do banco, no mesmo padrão já usado para os vínculos;
  - a validade é julgada pela data do pagamento;
  - nunca devolve erro 5xx ao provedor por regra de negócio (ADR-029).
- **PWA sem cache de API,** e o nginx não guarda o service worker em cache (ADR-030).
- **Demo pública preparada, não publicada** (ADR-031).
- **Na interface:**
  - "Meus dados" e "Avisos" viraram ícones no topo do portal, para a barra inferior não ficar apertada;
  - as abas dos Relatórios são próprias (o projeto não tem `@angular/animations`).

## 4. Testes (estado final)

| Suíte | Resultado |
|---|---|
| Backend: unidade + arquitetura | 160 ✅ |
| Backend: integração (Testcontainers, Postgres e Kafka reais) | 300 ✅ |
| Frontend (Vitest) + lint + build | 181 ✅, sem avisos |
| Ponta a ponta (Playwright contra o compose) | 5 ✅: dashboard, matrícula + pagamento, check-in por QR, PIX + aviso, PWA |
| CI do PR #5 | 4 jobs verdes |

## 5. Bugs encontrados e corrigidos no caminho

- **Fase 4, tela Recepção:** colar o código do QR e clicar em "Registrar" recarregava a página e perdia o código. O formulário usava `(ngSubmit)` sem `[formGroup]`. Foi achado pelo teste ponta a ponta.
- **Portal:** "treinos em 30 dias" contava 31 dias, e o Início e a Frequência mostravam números diferentes. Achado na revisão.
- **Relatórios:** a média por aula aparecia como "7.4", com ponto; agora sai "7,4". O seletor da Evasão mostrava 7 enquanto a consulta usava 14. Os dois foram achados nos prints.
- **Revisão independente da Fase 6, três problemas importantes, todos corrigidos com teste:**
  - um visitante podia tomar um login da demo de forma permanente;
  - um PIX pago no prazo podia ser descartado se o aluno reabrisse o PIX;
  - um erro inesperado no envio podia repetir o mesmo WhatsApp a cada 30 s.

Cada correção tem um teste que falhava antes e passa depois.

## 6. Pendências menores (não corrigidas, de propósito)

Os revisores marcaram estes pontos como menores. Não mexi neles para não aumentar o escopo; ficam para uma rodada de acabamento.

**Fase 4**
- O QR do aluno não cancela a requisição ao sair da tela.
- O diálogo de presença não usa `switchMap`.
- Token em branco recebe o 400 genérico.
- `aulas-abertas` aceita data sem hora.
- Há um WARN do Hibernate a cada 409 de check-in duplicado.
- Excluir um horário durante o primeiro check-in pode dar 500.

**Fase 5**
- Estados de erro silenciosos em algumas telas do portal.
- Relatórios sem cancelar requisições anteriores.
- Acessibilidade do gráfico e das abas pode melhorar.
- Não há um cartão próprio de "atrasadas" no dashboard.
- Não há aviso quando a demo sobe num banco que já tem academias reais.
- `instanceof` no controller de relatórios.
- `/eu/horarios` sem 404 para usuário sem cadastro de aluno.
- Uma asserção frouxa no E2E de check-in.

**Fase 6**
- **Webhook do PIX:**
  - `pagoEm` inválido vira 500;
  - não compara o valor pago (necessário com um provedor real);
  - a auditoria não traz o motivo "webhook simulado".
- **Avisos:**
  - o consumidor desiste de um evento depois de cerca de 10 s de banco fora;
  - token do WhatsApp expirado marca todos os avisos como falha;
  - telefone com DDD 10 é aceito;
  - o aviso de check-in não traz o nome da aula.
- **PWA:**
  - falta o ícone maskable de 192 px;
  - o diálogo do PIX não consulta o status sozinho.
- **Infra:**
  - o nginx sobrescreve o `X-Forwarded-Proto` do Caddy;
  - o perfil `kafka-sasl` não valida as credenciais na subida;
  - o guia não avisa sobre trocar a senha do banco num volume que já existe.
- **Testes:** faltam o do simulador com 404 fora de dev/demo e o do usuário mantido no reset.

## 7. O que depende de você

1. **Revisar e fazer o merge** do PR #5 e depois do PR #6. Eu não fiz merge, conforme a regra.
2. **Opcional, WhatsApp de verdade:**
   1. Crie um app na Meta, com um número WhatsApp Business.
   2. Aprove o template `locgym_aviso`.
   3. Preencha `WHATSAPP_TOKEN` e `WHATSAPP_PHONE_ID`.
   4. Ligue a opção na tela Academia.
3. **Opcional, pagamento real:** escolha um provedor (Mercado Pago, Asaas…) e implemente a porta `GatewayPagamento`. O webhook, a idempotência e a quitação já estão prontos.
4. **Opcional, demo online:** um VPS com Docker, um domínio e o `.env` de produção. O guia está em `docs/10-deploy.md`.
5. **Limpeza:** apagar as branches `fase-4-frequencia` (ainda existe local e no GitHub), `fase-5-portal-relatorios` e `fase-6-evolucao` depois dos merges.
