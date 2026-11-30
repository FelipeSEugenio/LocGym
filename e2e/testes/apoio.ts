import { APIRequestContext, expect, Page } from '@playwright/test';

export const SENHA_DEMO = 'demo1234';
export const TATAME_NORTE = '00000000-0000-4000-8000-000000000001';

/** Entra pela tela de login e espera a área inicial do perfil (escolhendo a academia se houver mais de uma). */
export async function entrar(page: Page, email: string, academia?: string, senha = SENHA_DEMO): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('E-mail').fill(email);
  await page.getByLabel('Senha').fill(senha);
  await page.getByRole('button', { name: 'Entrar' }).click();
  await page.waitForURL(/\/(admin|aluno|selecionar-academia)/);
  if (page.url().includes('selecionar-academia') && academia) {
    await page.getByText(academia).first().click();
  }
  await expect(page).toHaveURL(/\/(admin|aluno)/);
}

/** Token de acesso via API (para preparar dados sem passar pela interface). */
export async function tokenDe(request: APIRequestContext, email: string): Promise<string> {
  const r = await request.post('/api/v1/auth/login', { data: { email, senha: SENHA_DEMO } });
  expect(r.ok()).toBeTruthy();
  return (await r.json()).accessToken;
}

/** CPF válido aleatório (dígitos verificadores), para cadastrar alunos novos a cada execução. */
export function cpfAleatorio(): string {
  const base = Array.from({ length: 9 }, () => Math.floor(Math.random() * 10));
  const dv = (digitos: number[]) => {
    const soma = digitos.reduce((s, d, i) => s + d * (digitos.length + 1 - i), 0);
    const r = 11 - (soma % 11);
    return r >= 10 ? 0 : r;
  };
  const d1 = dv(base);
  const d2 = dv([...base, d1]);
  return [...base, d1, d2].join('');
}

/** Cliente da API já com token e contexto (academia + perfil). */
export async function api(request: APIRequestContext, email: string, academia: string, perfil: 'ADMIN' | 'ALUNO',
                          senha = SENHA_DEMO) {
  const r = await request.post('/api/v1/auth/login', { data: { email, senha } });
  expect(r.ok()).toBeTruthy();
  const headers = { Authorization: `Bearer ${(await r.json()).accessToken}`, 'X-Academia-Id': academia, 'X-Perfil': perfil };
  return {
    get: (url: string) => request.get(url, { headers }),
    post: (url: string, data: object = {}) => request.post(url, { headers, data }),
  };
}
