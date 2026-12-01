import { expect, test } from '@playwright/test';
import { cpfAleatorio, entrar } from './apoio';

test('admin cadastra um aluno, matricula no plano Mensal e registra o primeiro pagamento', async ({ page }) => {
  const sufixo = Date.now().toString(36);
  const nome = `Aluno E2E ${sufixo}`;
  await entrar(page, 'admin@tatame.example');

  await page.goto('/admin/alunos/novo');
  await page.getByLabel('Nome completo').fill(nome);
  await page.getByLabel('E-mail (login)').fill(`e2e-${sufixo}@teste.example`);
  await page.getByLabel('CPF').fill(cpfAleatorio());
  await page.getByLabel('Telefone').fill('11999990000');
  await page.getByLabel('Data de nascimento').fill('1995-05-10');
  await page.getByLabel('Endereço').fill('Rua dos Testes, 1');
  await page.getByLabel('Cidade').fill('São Paulo');
  await page.getByLabel('UF').fill('SP');
  await page.getByLabel('CEP').fill('01001000');
  await page.getByLabel('Senha inicial').fill('inicial-123');
  await page.getByRole('button', { name: 'Salvar' }).click();
  await expect(page).toHaveURL(/\/admin\/alunos$/);

  await page.goto('/admin/matriculas/nova');
  await page.getByLabel('Aluno').fill(nome);
  await page.getByRole('option', { name: nome }).click();
  await page.getByLabel('Plano').click();
  await page.getByRole('option', { name: /^Mensal/ }).click();
  await page.getByRole('button', { name: 'Matricular' }).click();
  await expect(page).toHaveURL(/\/admin\/matriculas\/[0-9a-f-]{36}$/);
  await expect(page.locator('.chip').first()).toHaveText('Pendente');

  await page.getByRole('button', { name: 'Registrar pagamento' }).first().click();
  await page.getByLabel('Forma de pagamento').click();
  await page.getByRole('option', { name: 'PIX' }).click();
  await page.getByRole('button', { name: 'Registrar', exact: true }).click();

  await expect(page.locator('.chip').first()).toHaveText('Ativa');
  await expect(page.getByText(/Paga/).first()).toBeVisible();
});
