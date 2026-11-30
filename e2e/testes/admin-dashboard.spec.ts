import { expect, test } from '@playwright/test';
import { entrar } from './apoio';

test('admin entra e vê o dashboard com os indicadores da academia de demonstração', async ({ page }) => {
  await entrar(page, 'admin@tatame.example');

  await expect(page).toHaveURL(/\/admin\/dashboard/);
  const ativos = page.locator('app-cartao-indicador', { hasText: 'Alunos ativos' }).locator('.valor');
  await expect(ativos).toHaveText(/^\d+$/);
  expect(Number(await ativos.textContent())).toBeGreaterThanOrEqual(20);
  await expect(page.locator('app-grafico-barras rect.barra')).toHaveCount(30);

  await page.getByRole('link', { name: 'Relatórios' }).click();
  await page.getByRole('tab', { name: 'Frequência' }).click();
  await expect(page.getByRole('heading', { name: 'Por professor' })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'Rafael Couto' })).toBeVisible();
});
