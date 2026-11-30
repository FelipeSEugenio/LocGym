import { TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { SwUpdate, VersionEvent } from '@angular/service-worker';
import { Subject } from 'rxjs';
import { AvisoAtualizacao } from './aviso-atualizacao';

describe('AvisoAtualizacao', () => {
  function montar(habilitado: boolean) {
    const eventos = new Subject<VersionEvent>();
    const sw = { isEnabled: habilitado, versionUpdates: eventos, activateUpdate: vi.fn(() => Promise.resolve(true)) };
    const acao = new Subject<void>();
    const snack = { open: vi.fn(() => ({ onAction: () => acao })) };
    const recarregar = vi.fn();
    TestBed.configureTestingModule({ providers: [{ provide: SwUpdate, useValue: sw }, { provide: MatSnackBar, useValue: snack }] });
    const aviso = TestBed.inject(AvisoAtualizacao);
    aviso.recarregar = recarregar;
    aviso.iniciar();
    return { eventos, sw, snack, acao, recarregar };
  }

  it('versaoProntaOfereceAtualizarEAtivaERecarrega', async () => {
    const { eventos, sw, snack, acao, recarregar } = montar(true);
    eventos.next({ type: 'VERSION_DETECTED', version: { hash: 'b' } });
    expect(snack.open).not.toHaveBeenCalled();
    eventos.next({ type: 'VERSION_READY', currentVersion: { hash: 'a' }, latestVersion: { hash: 'b' } });
    expect(snack.open).toHaveBeenCalledWith('Nova versão disponível', 'Atualizar');
    acao.next();
    await Promise.resolve();
    await Promise.resolve();
    expect(sw.activateUpdate).toHaveBeenCalled();
    expect(recarregar).toHaveBeenCalled();
  });

  it('semServiceWorkerNaoFazNada', () => {
    const { snack } = montar(false);
    expect(snack.open).not.toHaveBeenCalled();
  });
});
