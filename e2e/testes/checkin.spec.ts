import { expect, test } from '@playwright/test';
import { entrar, TATAME_NORTE, tokenDe } from './apoio';

test('aluno vê o QR Code e a recepção registra a presença colando o código', async ({ page, request, browser }) => {
  // O aluno abre "Meu QR Code" no portal.
  const aluno = await browser.newPage();
  await entrar(aluno, 'aluno@tatame.example');
  await expect(aluno).toHaveURL(/\/aluno\/inicio/);
  await aluno.getByRole('link', { name: 'Mostrar meu QR Code' }).click();
  await expect(aluno.locator('.qr svg')).toBeVisible();

  // O token que o QR carrega (o mesmo endpoint que a página usa).
  const token = await tokenDe(request, 'aluno@tatame.example');
  const r = await request.get('/api/v1/eu/qr-checkin', {
    headers: { Authorization: `Bearer ${token}`, 'X-Academia-Id': TATAME_NORTE, 'X-Perfil': 'ALUNO' },
  });
  expect(r.ok()).toBeTruthy();
  const codigo = (await r.json()).token as string;

  // A recepção cola o código (sem câmera no navegador de teste).
  await entrar(page, 'admin@tatame.example');
  await page.goto('/admin/recepcao');
  const opcoes = page.getByRole('radio');
  if ((await opcoes.count()) > 1) {
    await opcoes.first().check();
  }
  await page.getByLabel('Colar código do QR').fill(codigo);
  await page.getByRole('button', { name: 'Registrar' }).click();

  const resultado = page.locator('.resultado');
  await expect(resultado).toBeVisible();
  await expect(resultado).toContainText(/Ana Beatriz Souza|já registrad/i);
});
