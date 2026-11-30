import { expect, test } from '@playwright/test';
import { api, cpfAleatorio, entrar, TATAME_NORTE } from './apoio';

test('aluno paga a matrícula com PIX simulado e recebe o aviso de pagamento confirmado', async ({ page, request }) => {
  // Preparação pela API: aluno novo com matrícula PENDENTE (primeira cobrança vence hoje).
  const sufixo = Date.now().toString(36);
  const email = `pix-${sufixo}@teste.example`;
  const admin = await api(request, 'admin@tatame.example', TATAME_NORTE, 'ADMIN');
  const aluno = await (await admin.post('/api/v1/alunos', {
    nome: `Aluno PIX ${sufixo}`, email, cpf: cpfAleatorio(), telefone: '11999990000', dataNascimento: '1995-05-10',
    endereco: 'Rua dos Testes, 1', cidade: 'São Paulo', estado: 'SP', cep: '01001000', senhaInicial: 'inicial-123',
  })).json();
  const resposta = await (await admin.get('/api/v1/planos')).json();
  const planos = Array.isArray(resposta) ? resposta : resposta.itens;
  const mensal = planos.find((p: { nome: string }) => p.nome === 'Mensal');
  const hoje = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(new Date());
  expect((await admin.post('/api/v1/matriculas', { alunoId: aluno.id, planoId: mensal.id, dataInicio: hoje })).ok()).toBeTruthy();
  const primeiro = await request.post('/api/v1/auth/login', { data: { email, senha: 'inicial-123' } });
  await request.post('/api/v1/auth/trocar-senha', {
    headers: { Authorization: `Bearer ${(await primeiro.json()).accessToken}` },
    data: { senhaAtual: 'inicial-123', novaSenha: 'minha-senha-123' },
  });

  // O aluno paga pelo portal.
  await entrar(page, email, undefined, 'minha-senha-123');
  await page.goto('/aluno/pagamentos');
  await page.getByRole('button', { name: 'Pagar com PIX' }).click();
  await expect(page.getByLabel('PIX copia e cola')).toHaveValue(/^000201.*br\.gov\.bcb\.pix/);
  await page.getByRole('button', { name: 'Simular pagamento (demonstração)' }).click();
  await expect(page.locator('.chip', { hasText: 'Paga' })).toBeVisible();

  // O evento pagamento.registrado passa pelo outbox → Kafka → consumidor e vira aviso no portal.
  await expect.poll(async () => {
    await page.goto('/aluno/avisos');
    await page.waitForLoadState('networkidle');
    return page.locator('li', { hasText: 'Recebemos seu pagamento' }).count();
  }, { timeout: 30_000, intervals: [1_000, 2_000] }).toBeGreaterThan(0);

  // A matrícula ficou ativa.
  await page.goto('/aluno/plano');
  await expect(page.locator('.chip', { hasText: 'Ativa' })).toBeVisible();
});
