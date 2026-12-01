import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { MinhasCobrancas, PortalApi } from '../../../core/api/portal';
import { MeusPagamentos } from './meus-pagamentos';

const PAGINA: MinhasCobrancas = {
  situacao: { tipo: 'PENDENTE', vencimentoMaisAntigo: null, diasDeAtraso: null, proxima: { id: 'c2', vencimento: '2026-11-28', valor: 180 } },
  itens: [
    { id: 'c2', vencimento: '2026-11-28', periodoInicio: '2026-11-28', periodoFim: '2026-12-28', valor: 180, status: 'PENDENTE',
      dataPagamento: null, forma: null },
    { id: 'c1', vencimento: '2026-10-28', periodoInicio: '2026-10-28', periodoFim: '2026-11-28', valor: 180, status: 'PAGO',
      dataPagamento: '2026-10-27', forma: 'PIX' },
  ],
  pagina: 0, tamanho: 2, total: 3,
};

describe('MeusPagamentos', () => {
  it('mostraSituacaoChipsEPaginacao', () => {
    const cobrancas = vi.fn().mockReturnValue(of(PAGINA));
    TestBed.configureTestingModule({ imports: [MeusPagamentos], providers: [{ provide: PortalApi, useValue: { cobrancas } }] });
    const fixture = TestBed.createComponent(MeusPagamentos);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(el.textContent).toContain('vence em 28/11/2026');
    const chips = Array.from(el.querySelectorAll('.chip')).map((c) => c.textContent?.trim());
    expect(chips).toEqual(['Pendente', 'Paga']);
    expect(el.textContent).toContain('Paga em 27/10/2026 (PIX)');

    const proxima = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Próxima'))!;
    proxima.click();
    expect(cobrancas).toHaveBeenLastCalledWith(1, expect.any(Number));
  });

  it('pagarComPixSoNaProximaEAbreODialogo', () => {
    const cobrancas = vi.fn().mockReturnValue(of(PAGINA));
    const pix = { idExterno: 'X', copiaECola: '000201', valor: 180, expiraEm: '2026-11-30T18:30:00Z', simulavel: true };
    const gerarPix = vi.fn().mockReturnValue(of(pix));
    const dialogo = { open: vi.fn(() => ({ afterClosed: () => of('pago') })) };
    TestBed.configureTestingModule({ imports: [MeusPagamentos], providers: [{ provide: PortalApi, useValue: { cobrancas, gerarPix } }] });
    TestBed.overrideProvider(MatDialog, { useValue: dialogo });
    const fixture = TestBed.createComponent(MeusPagamentos);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    const botoes = Array.from(el.querySelectorAll('button')).filter((b) => b.textContent?.includes('Pagar com PIX'));
    expect(botoes).toHaveLength(1);
    botoes[0].click();
    expect(gerarPix).toHaveBeenCalledWith('c2');
    expect(dialogo.open).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ data: pix }));
    expect(cobrancas).toHaveBeenCalledTimes(2);
  });

  it('erroAoPaginarMantemAPaginaEMostraMensagem', () => {
    const cobrancas = vi.fn().mockReturnValueOnce(of(PAGINA))
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    TestBed.configureTestingModule({ imports: [MeusPagamentos], providers: [{ provide: PortalApi, useValue: { cobrancas } }] });
    const fixture = TestBed.createComponent(MeusPagamentos);
    fixture.detectChanges();
    fixture.componentInstance.ir(1);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(fixture.componentInstance.pagina()).toBe(0);
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Não foi possível carregar');
    expect(el.querySelectorAll('.lista li')).toHaveLength(2);
  });
});
