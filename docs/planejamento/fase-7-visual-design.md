# LocGym — Fase 7 (Identidade visual "Ponteira") — Design

Data: 2026-12-01
Status: aprovado pelo usuário em 2026-12-01
Base: proposta visual aprovada pelo usuário (direção **A · Ponteira**, artifact "LocGym — proposta visual"), [design geral](design.md) §1 (portfólio: primeira impressão do avaliador).

## 1. Intenção

O sistema está completo (Fases 1–6), mas usa o visual padrão do Angular Material: limpo e genérico. Como é um projeto de portfólio, a demo e os prints do README são a primeira coisa que o avaliador vê. Esta fase dá ao LocGym uma identidade própria tirada do Jiu-Jitsu: a **ponteira da faixa preta**. E corrige as pendências que um visitante da demo poderia notar.

## 2. Objetivos, não-objetivos, anti-objetivos

**Objetivos**
1. **Tema "Ponteira"** em cima do Angular Material.
   - Paleta: faixa `#1B1C21`, ponteira `#C8102E`, kimono `#1D3F8F` e névoa `#EEF1F6`.
   - Tipografia: Barlow Condensed (títulos e números) e Barlow (texto).
   - Modo escuro automático, conforme o aparelho.
2. **Componente "ponteira"** (faixa preta com a ponta vermelha e os graus brancos), usado como logo e como indicador de progresso.
3. **Página inicial pública**: o que o sistema faz, os logins de demonstração e os botões Entrar e Criar academia.
4. **Login e cadastro** com o layout da proposta: metade faixa, metade formulário.
5. **Painel admin responsivo**: menu grafite com o item ativo marcado pela ponteira, que vira gaveta abaixo de 900 px. Os indicadores do dashboard seguem a proposta: números grandes, vermelho só no que é problema.
6. **Portal do aluno**: o Início ganha a **meta de treinos do mês em graus** (4 graus = 12 treinos no mês, 1 grau a cada 3). Alerta de atraso em destaque e botão do QR em vermelho.
7. **Ícones da PWA, favicon e prints do README** refeitos na nova identidade.
8. **Pendências que o visitante pode ver**:
   - telas do portal sem mensagem de erro, inclusive depois de filtrar ou paginar;
   - Relatórios mostrando dados do período anterior depois de um erro, e respostas chegando fora de ordem;
   - diálogo do PIX que não percebe sozinho que o pagamento foi confirmado;
   - webhook respondendo 500 para `pagoEm` inválido, em vez de 400.

**Não-objetivos**
- Trocar de biblioteca (Tailwind etc.) ou reescrever componentes do Material. A decisão do usuário foi manter o Material.
- Mudar fluxos, regras ou textos de negócio, exceto o necessário para os estados de erro.
- Animações elaboradas. Só a da ponteira na entrada, desligada com `prefers-reduced-motion`.
- As demais pendências menores das Fases 4–6 (lista no relatório), que não aparecem para o visitante.

**Anti-objetivos**
- Quebrar a acessibilidade: o contraste tem de ficar ≥ 4,5:1 nos dois temas, o foco visível e os papéis ARIA dos quais os testes E2E dependem.
- Usar o vermelho como decoração. Ele marca só ação principal, atraso, falha e item ativo.
- Regressões: os 181 testes do frontend e os 5 E2E continuam verdes.

## 3. Abordagens consideradas

| Abordagem | Troca | Decisão |
|---|---|---|
| **Tema do Material 3** (paletas geradas a partir das cores da marca, `mat.theme` com tipografia própria) + poucos componentes próprios | Mantém componentes, acessibilidade e testes; o visual muda pela raiz (variáveis `--mat-sys-*`) | **Escolhida** (pelo usuário) |
| Migrar para Tailwind | Reescrita grande, conflita com o Material, risco de regressão | Descartada pelo usuário |
| Só CSS por cima dos componentes | Rápido, mas frágil a cada atualização do Material e não gera modo escuro coerente | Descartada |

Na identidade, o usuário escolheu a direção **A · Ponteira**. A **B · Tatame** foi descartada.

## 4. Decisões de construção

### 4.1 Tema
- **Paletas:** geradas pelo schematic oficial (`ng generate @angular/material:theme-color`). Primária a partir da ponteira `#C8102E`, terciária do kimono `#1D3F8F` e neutra da faixa `#1B1C21`. Ficam num `_tema.scss`.
- **Esquema de cor:** `color-scheme: light dark` no `body`, de modo que o modo escuro segue o aparelho.
- **Tipografia:** `typography: (plain-family: Barlow, brand-family: 'Barlow Condensed')`, carregada do Google Fonts (substitui o Roboto).
- **Superfícies do menu admin e da faixa do login:** cor fixa `#1B1C21` nos dois temas. É a "faixa". O conteúdo usa as superfícies do tema.

### 4.2 Componente `app-ponteira`
- **Entradas:** `graus` (0–4), `destaque` (0–1, quanto da faixa é ponta vermelha) e `tamanho`.
- **Acessibilidade:** `role="img"` com `aria-label` ("3 de 4 graus").
- **Usos:**
  - logo do app;
  - item ativo do menu;
  - meta de treinos no portal;
  - separador da página inicial.

### 4.3 Meta de treinos
- **Cálculo:** treinos ATIVOS no mês corrente; graus = `min(4, floor(treinos / 3))`.
- **Texto:**
  - abaixo da meta: "Faltam N treinos para fechar o mês";
  - ao chegar em 4 graus: "Meta do mês completa".
- **Origem dos dados:** `/eu/checkins` com `de` = dia 1 do mês. Não precisa de backend novo.
- A meta fixa de 12 é decisão minha; pode virar configuração da academia depois.

### 4.4 Página inicial (`/`)
- **Faixa superior grafite:** ponteira, título "Sua academia em dia, do tatame ao caixa." e Entrar / Criar minha academia.
- **Três blocos curtos, cada um com o recurso desenhado:**
  - recepção por QR Code;
  - cobrança e PIX;
  - relatórios.
- **Bloco "Experimente a demonstração"** com os logins de demo.
  - Os logins vêm de um endpoint público novo, `GET /api/v1/publico/demonstracao`, que só existe no perfil `demo` e devolve e-mail e papel de cada login.
  - Fora do perfil `demo` a resposta é 404 e o bloco não aparece, para não mostrar logins inexistentes numa instalação real.
- **Rodapé:** link para o repositório.
- O status do backend sai do destaque e fica discreto no rodapé.

### 4.5 Pendências visíveis
- **Estados de erro no portal:** toda chamada tem `error`, que mostra a mensagem em vez de deixar a tela vazia. Isso vale também depois de filtrar ou paginar, e a página atual só muda quando a resposta chega.
- **Relatórios:** cada bloco cancela a requisição anterior (`switchMap` por bloco). Em caso de erro, limpa os dados daquele bloco e mostra a mensagem.
- **Diálogo do PIX:** consulta o status a cada 5 s enquanto aberto, por um endpoint novo `GET /api/v1/eu/pix/{idExterno}` → `{status}`, que só devolve o PIX do próprio aluno. Ao ficar PAGO, fecha como pago. A consulta para ao fechar o diálogo.
- **Webhook:** `pagoEm` inválido → 400 `WEBHOOK_INVALIDO`.

## 5. Testes
- **Frontend:**
  - `app-ponteira`: graus, `aria-label` e limites;
  - meta de graus: 0, 2, 3, 11, 12 e 20 treinos;
  - estados de erro de cada página do portal;
  - Relatórios: resposta antiga descartada e erro limpando o bloco;
  - diálogo do PIX: consulta e fechamento ao pagar;
  - menu admin em modo gaveta abaixo de 900 px;
  - página inicial: logins de demo só quando o endpoint de demonstração responde.
- **Backend:**
  - `PagamentoOnlineIT`: status do PIX só do próprio aluno, e 400 com `pagoEm` inválido.
  - Endpoint de demonstração: 200 com os logins no perfil `demo` e 404 fora dele.
- **E2E:** os 5 atuais continuam verdes; o de PWA passa a conferir os novos ícones. Os prints são refeitos pelo projeto `prints`.
- **Conferência visual:** prints nos dois temas e no celular (390 px), revisados antes do commit final.

## 6. Deixado para o construtor
- Os tons exatos gerados pelo schematic. Ajustes só se o contraste falhar.
- Espaçamentos e raios: 6 px nos controles, 10 px nos cartões e 999 px só no botão do QR.
- A arte dos três blocos da página inicial, em SVG próprio no estilo da ponteira.

## 7. Decisões minhas (revisáveis)
1. Meta de treinos fixa em 12 por mês (4 graus).
2. O modo escuro segue o aparelho, sem botão de alternar.
3. Logins de demo na página inicial, só no perfil `demo`, por um endpoint público próprio.
4. Endpoint novo de status do PIX para o diálogo perceber o pagamento sozinho.
