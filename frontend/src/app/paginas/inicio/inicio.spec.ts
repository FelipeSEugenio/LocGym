import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { VINCULO_ADMIN } from '../../core/auth/testes-apoio';
import { ContextoService } from '../../core/contexto/contexto.service';
import { EstadoBackend, SaudeService } from '../../core/saude/saude.service';
import { PublicoApi } from '../../core/api/publico';
import { HttpErrorResponse } from '@angular/common/http';
import { throwError } from 'rxjs';
import { Inicio } from './inicio';

const LOGINS = { logins: [
  { email: 'admin@tatame.example', papel: 'ADMIN', descricao: 'Painel da Tatame Norte' },
  { email: 'aluno@tatame.example', papel: 'ALUNO', descricao: 'Aluna em dia' },
] };

function renderizar(estado: EstadoBackend, logado = false, demo: unknown = LOGINS) {
  localStorage.clear();
  TestBed.configureTestingModule({
    imports: [Inicio],
    providers: [
      provideRouter([]),
      { provide: SaudeService, useValue: { verificar: () => of(estado) } },
      { provide: PublicoApi, useValue: { demonstracao: () => demo instanceof HttpErrorResponse
        ? throwError(() => demo) : of(demo) } },
      {
        provide: AuthService,
        useValue: {
          autenticado: () => logado,
          usuario: () => (logado ? { id: 'u1', nome: 'Ana', email: 'a@x.com', deveTrocarSenha: false } : null),
          vinculos: () => (logado ? [VINCULO_ADMIN] : []),
        },
      },
    ],
  });
  if (logado) {
    TestBed.inject(ContextoService).selecionar('a1', 'ADMIN');
  }
  const navegar = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  const fixture = TestBed.createComponent(Inicio);
  fixture.detectChanges();
  return { el: fixture.nativeElement as HTMLElement, navegar };
}

describe('Inicio', () => {
  it('exibeOnlineComEntrarECriarAcademia', () => {
    const { el } = renderizar('online');
    expect(el.textContent).toContain('Backend online');
    const links = Array.from(el.querySelectorAll('a')).map((a) => [a.textContent?.trim(), a.getAttribute('href')]);
    expect(links).toContainEqual(['Entrar', '/login']);
    expect(links).toContainEqual(['Criar minha academia', '/criar-academia']);
  });

  it('exibeIndisponivelQuandoHealthFalha', () => {
    const erros = vi.spyOn(console, 'error');
    const { el } = renderizar('indisponivel');
    expect(el.textContent).toContain('Backend indisponível');
    expect(erros).not.toHaveBeenCalled();
  });

  it('usuarioLogadoVaiDiretoParaSuaArea', () => {
    const { navegar } = renderizar('online', true);
    expect(navegar).toHaveBeenCalledWith('/admin');
  });

  it('mostraLoginsDaDemonstracao', () => {
    const { el } = renderizar('online');
    const bloco = el.querySelector('.demo') as HTMLElement;
    expect(bloco.textContent).toContain('admin@tatame.example');
    expect(bloco.textContent).toContain('Painel da Tatame Norte');
    expect(bloco.textContent).toContain('demo1234');
  });

  it('semDemonstracaoNaoMostraLogins', () => {
    const { el } = renderizar('online', false, new HttpErrorResponse({ status: 404 }));
    expect(el.querySelector('.demo')).toBeNull();
    expect(el.textContent).not.toContain('demo1234');
  });

  it('apresentaOSistema', () => {
    const { el } = renderizar('online');
    expect(el.querySelector('h1')?.textContent).toContain('Sua academia em dia, do tatame ao caixa.');
    expect(el.querySelectorAll('.recurso')).toHaveLength(3);
    expect(el.querySelector('app-ponteira')).not.toBeNull();
  });

  it('rodapeTemLinkParaORepositorio', () => {
    const { el } = renderizar('online');
    expect(el.querySelector('footer a[href="https://github.com/FelipeSEugenio/LocGym"]')).not.toBeNull();
  });
});
