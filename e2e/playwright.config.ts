import { defineConfig, devices } from '@playwright/test';

/**
 * Roda contra o sistema no ar (por padrão o docker compose em http://localhost:4200, com o perfil demo).
 * Os testes mudam dados da academia de demonstração; rodam em série para não disputarem o mesmo aluno.
 */
export default defineConfig({
  testDir: './testes',
  fullyParallel: false,
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: process.env.E2E_URL ?? 'http://localhost:4200',
    locale: 'pt-BR',
    timezoneId: 'America/Sao_Paulo',
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] }, testIgnore: /prints\.spec\.ts/ },
    { name: 'prints', use: { ...devices['Desktop Chrome'], contextOptions: { reducedMotion: 'reduce' } }, testMatch: /prints\.spec\.ts/ },
  ],
});
