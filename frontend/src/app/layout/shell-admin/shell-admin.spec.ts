import { BreakpointObserver, BreakpointState } from '@angular/cdk/layout';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ContextoService } from '../../core/contexto/contexto.service';
import { SeletorContexto } from '../seletor-contexto/seletor-contexto';
import { ShellAdmin } from './shell-admin';

@Component({ selector: 'app-seletor-contexto', template: '' })
class SeletorFalso {}

@Component({ template: 'página' })
class Pagina {}

async function montar(celular: boolean) {
  const estado = new BehaviorSubject<BreakpointState>({ matches: celular, breakpoints: {} });
  TestBed.configureTestingModule({
    imports: [ShellAdmin],
    providers: [
      provideRouter([{ path: 'alunos', component: Pagina }, { path: 'planos', component: Pagina }]),
      { provide: BreakpointObserver, useValue: { observe: () => estado } },
      { provide: AuthService, useValue: { vinculos: () => [] } },
      { provide: ContextoService, useValue: { atual: () => null } },
    ],
  });
  TestBed.overrideComponent(ShellAdmin, { remove: { imports: [SeletorContexto] }, add: { imports: [SeletorFalso] } });
  const fixture = TestBed.createComponent(ShellAdmin);
  fixture.detectChanges();
  await fixture.whenStable();
  return { fixture, comp: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
}

describe('ShellAdmin', () => {
  it('modoDesktopMantemMenuAberto', async () => {
    const { comp, el } = await montar(false);
    expect(comp.menu().mode).toBe('side');
    expect(comp.menu().opened).toBe(true);
    expect(el.querySelector('button[aria-label="Abrir menu"]')).toBeNull();
  });

  it('modoCelularUsaGaveta', async () => {
    const { comp, el } = await montar(true);
    expect(comp.menu().mode).toBe('over');
    expect(comp.menu().opened).toBe(false);
    expect(el.querySelector('button[aria-label="Abrir menu"]')).not.toBeNull();
  });

  it('fechaAGavetaAoNavegarNoModoCelular', async () => {
    const { fixture, comp } = await montar(true);
    await comp.menu().open();
    expect(comp.menu().opened).toBe(true);
    await TestBed.inject(Router).navigateByUrl('/planos');
    fixture.detectChanges();
    await fixture.whenStable();
    expect(comp.menu().opened).toBe(false);
  });
});
