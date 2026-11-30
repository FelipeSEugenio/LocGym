import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { Indicadores, RelatoriosApi } from '../../../core/api/relatorios';
import { Dashboard } from './dashboard';

const INDICADORES: Indicadores = {
  alunos: { ativos: 28, inativos: 2, cancelados: 1 },
  matriculas: { PENDENTE: 1, ATIVA: 24, VENCIDA: 2, SUSPENSA: 1, CANCELADA: 3 },
  inadimplentes: 5,
  cobrancas: { pendentes: { qtd: 4, valor: 720 }, atrasadas: { qtd: 5, valor: 900 } },
  recebidosNoMes: { qtd: 18, valor: 3420 },
  checkinsHoje: 7,
  frequencia30Dias: Array.from({ length: 30 }, (_, i) => ({ data: `2026-11-${String(i + 1).padStart(2, '0')}`, total: i })),
};

describe('Dashboard', () => {
  it('mostraOsIndicadoresComLinksEGrafico', () => {
    TestBed.configureTestingModule({
      imports: [Dashboard],
      providers: [provideRouter([]), { provide: RelatoriosApi, useValue: { indicadores: () => of(INDICADORES) } }],
    });
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const cartoes = Array.from(el.querySelectorAll('app-cartao-indicador')).map((c) =>
      Array.from(c.querySelectorAll('.titulo, .valor, .detalhe')).map((e) => e.textContent?.trim()).join(' '));

    expect(cartoes.some((c) => c?.startsWith('Alunos ativos 28'))).toBe(true);
    expect(cartoes.some((c) => c?.includes('Matrículas ativas 24') && c.includes('2 vencidas'))).toBe(true);
    expect(cartoes.some((c) => c?.includes('Inadimplentes 5'))).toBe(true);
    expect(cartoes.some((c) => /Recebido no mês R\$\s3\.420,00/.test(c ?? ''))).toBe(true);
    expect(cartoes.some((c) => c?.includes('Check-ins hoje 7'))).toBe(true);
    expect(el.querySelector('a[href="/admin/inadimplencia"]')).not.toBeNull();
    expect(el.querySelectorAll('app-grafico-barras rect.barra')).toHaveLength(30);
  });
});
