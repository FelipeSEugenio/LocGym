import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { PortalApi } from '../../../core/api/portal';
import { MeusHorarios } from './meus-horarios';

describe('MeusHorarios', () => {
  it('agrupaPorDiaEDestacaHoje', () => {
    TestBed.configureTestingModule({ imports: [MeusHorarios], providers: [{ provide: PortalApi, useValue: { horarios: () => of([
      { diaSemana: 1, inicio: '07:00', fim: '08:00', tipo: 'Gi — manhã', professorNome: 'Rafael' },
      { diaSemana: 1, inicio: '19:00', fim: '20:30', tipo: 'Gi', professorNome: 'Rafael' },
      { diaSemana: 3, inicio: '12:00', fim: '13:00', tipo: 'Gi — almoço', professorNome: 'Marcos' },
    ]) } }] });
    const fixture = TestBed.createComponent(MeusHorarios);
    fixture.componentInstance.hoje.set(3);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    const dias = Array.from(el.querySelectorAll('.dia h3')).map((h) => h.textContent?.trim());
    expect(dias).toEqual(['Segunda', 'Quarta · hoje']);
    expect(el.querySelectorAll('.dia')[0].querySelectorAll('li')).toHaveLength(2);
    expect(el.querySelector('.dia.hoje')?.textContent).toContain('12:00–13:00');
    expect(el.textContent).toContain('Marcos');
  });

  it('semGradeMostraAviso', () => {
    TestBed.configureTestingModule({ imports: [MeusHorarios], providers: [{ provide: PortalApi, useValue: { horarios: () => of([]) } }] });
    const fixture = TestBed.createComponent(MeusHorarios);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('A academia ainda não publicou a grade');
  });

  it('erroMostraMensagem', () => {
    TestBed.configureTestingModule({ imports: [MeusHorarios], providers: [{ provide: PortalApi, useValue: {
      horarios: () => throwError(() => new HttpErrorResponse({ status: 0 })) } }] });
    const fixture = TestBed.createComponent(MeusHorarios);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="alert"]')).not.toBeNull();
    expect(el.textContent).not.toContain('ainda não publicou');
  });
});
