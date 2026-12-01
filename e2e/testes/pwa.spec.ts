import { expect, test } from '@playwright/test';

test('o app é uma PWA instalável: manifest válido e service worker ativo', async ({ page, request }) => {
  const manifest = await (await request.get('/manifest.webmanifest')).json();
  expect(manifest.name).toBe('LocGym');
  expect(manifest.display).toBe('standalone');
  expect(manifest.theme_color).toBe('#1b1c21');
  expect(manifest.icons.filter((i: { purpose: string }) => i.purpose === 'maskable')).toHaveLength(2);
  expect(manifest.icons.map((i: { sizes: string }) => i.sizes)).toEqual(expect.arrayContaining(['192x192', '512x512']));

  const ngsw = await (await request.get('/ngsw.json')).json();
  expect(ngsw.dataGroups ?? []).toEqual([]);

  await page.goto('/login');
  await expect(page.locator('link[rel="manifest"]')).toHaveAttribute('href', 'manifest.webmanifest');
  const ativo = await page.evaluate(async () => {
    const registro = await Promise.race([
      navigator.serviceWorker.ready,
      new Promise<null>((resolver) => setTimeout(() => resolver(null), 45_000)),
    ]);
    return !!registro?.active;
  });
  expect(ativo).toBe(true);
});
