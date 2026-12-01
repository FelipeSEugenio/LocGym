import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';
import { PixGerado, PortalApi } from '../../core/api/portal';
import { DialogoPix } from './dialogo-pix';

const PIX: PixGerado = {
  idExterno: 'ABC123', copiaECola: '00020101021226360014br.gov.bcb.pix0114114447770001615204000053039865406180.006304ABCD',
  valor: 180, expiraEm: '2026-11-30T18:30:00Z', simulavel: true,
};

function montar(pix: PixGerado) {
  const fechar = vi.fn();
  const api = { simularPagamento: vi.fn(() => of({ resultado: 'CONFIRMADO' })),
    statusPix: vi.fn().mockReturnValueOnce(of({ status: 'CRIADO' })).mockReturnValue(of({ status: 'PAGO' })) };
  TestBed.configureTestingModule({
    imports: [DialogoPix],
    providers: [{ provide: MAT_DIALOG_DATA, useValue: pix }, { provide: MatDialogRef, useValue: { close: fechar } },
      { provide: PortalApi, useValue: api }],
  });
  const fixture = TestBed.createComponent(DialogoPix);
  fixture.detectChanges();
  return { fixture, fechar, api, el: fixture.nativeElement as HTMLElement };
}

describe('DialogoPix', () => {
  it('mostraValorCopiaEColaEQr', async () => {
    const { fixture, el } = montar(PIX);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.textContent).toMatch(/R\$\s180,00/);
    expect((el.querySelector('textarea') as HTMLTextAreaElement).value).toBe(PIX.copiaECola);
    expect(el.querySelector('.qr svg')).not.toBeNull();
  });

  it('simularConfirmaEFechaComoPago', () => {
    const { el, api, fechar } = montar(PIX);
    const simular = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Simular'))!;
    simular.click();
    expect(api.simularPagamento).toHaveBeenCalledWith('ABC123');
    expect(fechar).toHaveBeenCalledWith('pago');
  });

  it('semSimuladorForaDaDemonstracao', () => {
    const { el } = montar({ ...PIX, simulavel: false });
    expect(Array.from(el.querySelectorAll('button')).some((b) => b.textContent?.includes('Simular'))).toBe(false);
  });

  it('fechaComoPagoQuandoOStatusMuda', () => {
    vi.useFakeTimers();
    try {
      const { api, fechar } = montar({ ...PIX, simulavel: false });
      vi.advanceTimersByTime(5_000);
      expect(api.statusPix).toHaveBeenCalledWith('ABC123');
      expect(fechar).not.toHaveBeenCalled();
      vi.advanceTimersByTime(5_000);
      expect(fechar).toHaveBeenCalledWith('pago');
    } finally {
      vi.useRealTimers();
    }
  });

  it('paraDeConsultarAoFechar', () => {
    vi.useFakeTimers();
    try {
      const { fixture, api } = montar(PIX);
      fixture.destroy();
      vi.advanceTimersByTime(20_000);
      expect(api.statusPix).not.toHaveBeenCalled();
    } finally {
      vi.useRealTimers();
    }
  });
});
