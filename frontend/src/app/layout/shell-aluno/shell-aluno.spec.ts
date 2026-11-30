import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AvisosApi } from '../../core/api/notificacoes';
import { ShellAluno } from './shell-aluno';
import { SeletorContexto } from '../seletor-contexto/seletor-contexto';
import { Component } from '@angular/core';

@Component({ selector: 'app-seletor-contexto', template: '' })
class SeletorFalso {}

describe('ShellAluno', () => {
  it('mostraQuantosAvisosNaoLidos', () => {
    TestBed.configureTestingModule({
      imports: [ShellAluno],
      providers: [provideRouter([]), { provide: AvisosApi, useValue: { meus: () => of({ itens: [], pagina: 0, tamanho: 1, total: 3, naoLidos: 3 }) } }],
    });
    TestBed.overrideComponent(ShellAluno, { remove: { imports: [SeletorContexto] }, add: { imports: [SeletorFalso] } });
    const fixture = TestBed.createComponent(ShellAluno);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('a[aria-label="Avisos: 3 novos"]')).not.toBeNull();
    expect(el.querySelector('.mat-badge-content')?.textContent?.trim()).toBe('3');
  });
});
