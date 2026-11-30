import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AvisosApi, MeusAvisos } from '../../../core/api/notificacoes';
import { MeusAvisosPagina } from './meus-avisos';

const AVISOS: MeusAvisos = {
  itens: [
    { id: 'a2', tipo: 'COBRANCA_ATRASADA', mensagem: 'Sua mensalidade venceu.', criadaEm: '2026-11-30T15:00:00Z', lida: false },
    { id: 'a1', tipo: 'CHECKIN_CONFIRMADO', mensagem: 'Presença registrada.', criadaEm: '2026-11-29T22:10:00Z', lida: true },
  ],
  pagina: 0, tamanho: 20, total: 2, naoLidos: 1,
};

describe('MeusAvisosPagina', () => {
  it('mostraOsAvisosDestacaNaoLidosEMarcaComoLidos', () => {
    const api = { meus: vi.fn(() => of(AVISOS)), marcarLidos: vi.fn(() => of({ marcados: 1 })) };
    TestBed.configureTestingModule({ imports: [MeusAvisosPagina], providers: [{ provide: AvisosApi, useValue: api }] });
    const fixture = TestBed.createComponent(MeusAvisosPagina);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    const itens = el.querySelectorAll('li');
    expect(itens).toHaveLength(2);
    expect(itens[0].classList).toContain('nao-lido');
    expect(itens[1].classList).not.toContain('nao-lido');
    expect(el.textContent).toContain('Sua mensalidade venceu.');
    expect(el.textContent).toContain('30/11/2026');
    expect(api.marcarLidos).toHaveBeenCalledTimes(1);
  });

  it('semAvisosNaoMarcaNada', () => {
    const api = { meus: vi.fn(() => of({ ...AVISOS, itens: [], total: 0, naoLidos: 0 })), marcarLidos: vi.fn() };
    TestBed.configureTestingModule({ imports: [MeusAvisosPagina], providers: [{ provide: AvisosApi, useValue: api }] });
    const fixture = TestBed.createComponent(MeusAvisosPagina);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Nenhum aviso por enquanto');
    expect(api.marcarLidos).not.toHaveBeenCalled();
  });
});
