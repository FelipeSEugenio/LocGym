import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, Subject, throwError } from 'rxjs';
import { MeusCheckins, PortalApi } from '../../../core/api/portal';
import { MinhaFrequencia } from './minha-frequencia';

const RESPOSTA: MeusCheckins = {
  itens: [
    { data: '2026-11-23', hora: '19:05', tipo: 'Gi', aulaInicio: '19:00', professorNome: 'Rafael', origem: 'QR', pontualidade: 'PONTUAL' },
    { data: '2026-11-22', hora: '10:00', tipo: null, aulaInicio: null, professorNome: null, origem: 'QR', pontualidade: null },
  ],
  pagina: 0, tamanho: 20, total: 2, resumo: { total: 2, comAula: 1, pontuais: 1 },
};

describe('MinhaFrequencia', () => {
  it('mostraResumoEListaComLivre', () => {
    const checkins = vi.fn().mockReturnValue(of(RESPOSTA));
    TestBed.configureTestingModule({ imports: [MinhaFrequencia], providers: [{ provide: PortalApi, useValue: { checkins } }] });
    const fixture = TestBed.createComponent(MinhaFrequencia);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(el.textContent).toContain('2 treinos');
    expect(el.textContent).toContain('100% pontual');
    expect(el.textContent).toContain('Treino livre');
    expect(el.textContent).toContain('Gi · 19:00');
    expect(checkins).toHaveBeenCalledWith(expect.objectContaining({ pagina: 0 }));
  });

  it('filtroDePeriodoReenviaAsDatas', () => {
    const checkins = vi.fn().mockReturnValue(of(RESPOSTA));
    TestBed.configureTestingModule({ imports: [MinhaFrequencia], providers: [{ provide: PortalApi, useValue: { checkins } }] });
    const fixture = TestBed.createComponent(MinhaFrequencia);
    fixture.detectChanges();
    fixture.componentInstance.filtrar('2026-10-01', '2026-10-31');
    expect(checkins).toHaveBeenLastCalledWith({ de: '2026-10-01', ate: '2026-10-31', pagina: 0, tamanho: 20 });
  });

  it('erroAoFiltrarMostraMensagem', () => {
    const checkins = vi.fn().mockReturnValueOnce(of(RESPOSTA)).mockReturnValueOnce(throwError(() =>
      new HttpErrorResponse({ status: 400, error: { detail: 'Período inválido' } })));
    TestBed.configureTestingModule({ imports: [MinhaFrequencia], providers: [{ provide: PortalApi, useValue: { checkins } }] });
    const fixture = TestBed.createComponent(MinhaFrequencia);
    fixture.detectChanges();
    fixture.componentInstance.filtrar('2026-12-01', '2026-11-01');
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent).toContain('Período inválido');
  });

  it('erroAoFiltrarMantemOPeriodoAnterior', () => {
    const checkins = vi.fn().mockReturnValueOnce(of({ ...RESPOSTA, total: 40 }))
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 }))).mockReturnValue(of(RESPOSTA));
    TestBed.configureTestingModule({ imports: [MinhaFrequencia], providers: [{ provide: PortalApi, useValue: { checkins } }] });
    const fixture = TestBed.createComponent(MinhaFrequencia);
    fixture.detectChanges();
    const anterior = fixture.componentInstance.periodo();
    fixture.componentInstance.filtrar('2026-10-01', '2026-10-31');
    expect(fixture.componentInstance.periodo()).toEqual(anterior);
    fixture.componentInstance.carregarMais();
    expect(checkins).toHaveBeenLastCalledWith({ ...anterior, pagina: 1, tamanho: 20 });
  });

  it('respostaAntigaDoFiltroEhDescartada', () => {
    const antiga = new Subject<unknown>();
    const nova = new Subject<unknown>();
    const checkins = vi.fn().mockReturnValueOnce(of(RESPOSTA)).mockReturnValueOnce(antiga).mockReturnValueOnce(nova);
    TestBed.configureTestingModule({ imports: [MinhaFrequencia], providers: [{ provide: PortalApi, useValue: { checkins } }] });
    const fixture = TestBed.createComponent(MinhaFrequencia);
    fixture.detectChanges();
    fixture.componentInstance.filtrar('2026-09-01', '2026-09-30');
    fixture.componentInstance.filtrar('2026-10-01', '2026-10-31');
    nova.next({ ...RESPOSTA, resumo: { total: 5, comAula: 5, pontuais: 5 } });
    antiga.next({ ...RESPOSTA, resumo: { total: 99, comAula: 0, pontuais: 0 } });
    expect(fixture.componentInstance.dados()?.resumo.total).toBe(5);
    expect(fixture.componentInstance.periodo()).toEqual({ de: '2026-10-01', ate: '2026-10-31' });
  });
});
