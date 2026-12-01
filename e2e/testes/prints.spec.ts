import { expect, test } from '@playwright/test';
import { entrar } from './apoio';

/** Gera os prints do README em docs/imagens (npm run prints, com o compose de demonstração no ar). */
const DESTINO = '../docs/imagens';

test('prints do painel admin', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 860 });
  await entrar(page, 'admin@tatame.example');
  await expect(page.locator('app-grafico-barras rect.barra')).toHaveCount(30);
  await page.screenshot({ path: `${DESTINO}/dashboard.png` });

  await page.getByRole('link', { name: 'Relatórios' }).click();
  await page.getByRole('tab', { name: 'Frequência' }).click();
  await expect(page.getByRole('cell', { name: 'Rafael Couto' })).toBeVisible();
  await page.mouse.move(5, 500);
  await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
  await page.screenshot({ path: `${DESTINO}/relatorios.png` });

  await page.getByRole('tab', { name: 'Financeiro' }).click();
  await expect(page.getByRole('heading', { name: 'Por forma de pagamento' })).toBeVisible();
  await page.screenshot({ path: `${DESTINO}/relatorio-financeiro.png` });

  await page.getByRole('tab', { name: 'Evasão' }).click();
  await expect(page.getByRole('columnheader', { name: 'Sem treinar' })).toBeVisible();
  await page.screenshot({ path: `${DESTINO}/relatorio-evasao.png` });

  await page.getByRole('link', { name: 'Notificações' }).click();
  await expect(page.locator('.chip', { hasText: 'Falhou' })).toBeVisible();
  await page.screenshot({ path: `${DESTINO}/notificacoes.png` });

  await page.getByRole('link', { name: 'Recepção' }).click();
  await expect(page.getByLabel('Colar código do QR')).toBeVisible();
  await page.screenshot({ path: `${DESTINO}/recepcao.png` });
});

test('prints do portal do aluno no celular', async ({ browser }) => {
  const contexto = await browser.newContext({ reducedMotion: 'reduce', viewport: { width: 390, height: 844 }, deviceScaleFactor: 2,
    isMobile: true, hasTouch: true, locale: 'pt-BR', timezoneId: 'America/Sao_Paulo' });
  const page = await contexto.newPage();
  await entrar(page, 'atrasado@tatame.example');
  await expect(page.getByText(/Atrasado há/)).toBeVisible();
  await page.screenshot({ path: `${DESTINO}/portal-inicio.png` });

  await page.goto('/aluno/pagamentos');
  await page.getByRole('button', { name: 'Pagar com PIX' }).click();
  await expect(page.getByLabel('PIX copia e cola')).toBeVisible();
  await page.waitForTimeout(300);
  await page.screenshot({ path: `${DESTINO}/portal-pix.png` });
  await page.keyboard.press('Escape');

  await page.goto('/aluno/frequencia');
  await expect(page.getByText(/treinos?/).first()).toBeVisible();
  await page.screenshot({ path: `${DESTINO}/portal-frequencia.png` });

  await entrar(page, 'aluno@tatame.example');
  await page.goto('/aluno/meu-qr');
  await expect(page.locator('.qr svg')).toBeVisible();
  await page.screenshot({ path: `${DESTINO}/portal-qr.png` });
  await contexto.close();
});

test('prints no modo escuro e página inicial', async ({ browser }) => {
  const claro = await browser.newContext({ reducedMotion: 'reduce', viewport: { width: 1366, height: 860 }, locale: 'pt-BR' });
  const inicio = await claro.newPage();
  await inicio.goto('/');
  await expect(inicio.getByRole('heading', { name: 'Experimente com a academia de demonstração' })).toBeVisible();
  await inicio.screenshot({ path: `${DESTINO}/inicio.png` });
  await claro.close();

  const escuro = await browser.newContext({ reducedMotion: 'reduce', viewport: { width: 1366, height: 860 }, colorScheme: 'dark', locale: 'pt-BR',
    timezoneId: 'America/Sao_Paulo' });
  const page = await escuro.newPage();
  await entrar(page, 'admin@tatame.example');
  await expect(page.locator('app-grafico-barras rect.barra')).toHaveCount(30);
  await page.screenshot({ path: `${DESTINO}/dashboard-escuro.png` });
  await escuro.close();

  const celular = await browser.newContext({ reducedMotion: 'reduce', viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true,
    hasTouch: true, colorScheme: 'dark', locale: 'pt-BR', timezoneId: 'America/Sao_Paulo' });
  const portal = await celular.newPage();
  await entrar(portal, 'aluno@tatame.example');
  await expect(portal.getByText('Treinos neste mês')).toBeVisible();
  await portal.screenshot({ path: `${DESTINO}/portal-inicio-escuro.png` });
  await celular.close();
});
