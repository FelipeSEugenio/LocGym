import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { MinhasMatriculas, PortalApi } from '../../../core/api/portal';
import { MeuPlano } from './meu-plano';

function montar(m: MinhasMatriculas) {
  TestBed.configureTestingModule({ imports: [MeuPlano], providers: [{ provide: PortalApi, useValue: { matriculas: () => of(m) } }] });
  const fixture = TestBed.createComponent(MeuPlano);
  fixture.detectChanges();
  return fixture.nativeElement as HTMLElement;
}

describe('MeuPlano', () => {
  it('mostraVigenteEHistorico', () => {
    const el = montar({
      vigente: { id: 'm2', status: 'SUSPENSA', dataInicio: '2026-09-15', vigenteAte: '2026-12-15', planoNome: 'Trimestral',
        valor: 495, periodicidade: 'TRIMESTRAL', suspensaDesde: '2026-11-17' },
      anteriores: [{ id: 'm1', status: 'CANCELADA', dataInicio: '2025-01-05', vigenteAte: '2025-05-05', planoNome: 'Mensal',
        motivo: 'Mudou de cidade' }],
    });
    const texto = el.textContent ?? '';
    expect(texto).toContain('Trimestral');
    expect(texto).toContain('Suspensa');
    expect(texto).toContain('15/12/2026');
    expect(texto).toContain('17/11/2026');
    expect(texto).toMatch(/R\$\s495,00/);
    expect(texto).toContain('Mudou de cidade');
  });

  it('semMatriculaMostraEstadoVazio', () => {
    const el = montar({ vigente: null, anteriores: [] });
    expect(el.textContent).toContain('Você não tem matrícula ativa');
  });
});
