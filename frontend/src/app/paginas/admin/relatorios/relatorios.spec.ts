import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { Agrupamento, RelatoriosApi } from '../../../core/api/relatorios';
import { Relatorios } from './relatorios';

const VAZIO = { de: '2026-10-25', ate: '2026-11-23', resumo: { total: 0, livres: 0, pontualidadePct: null }, pagina: 0, tamanho: 0, total: 0 };

function api(sobrescrever: Partial<Record<'financeiro' | 'frequencia', unknown>> = {}) {
  return {
    indicadores: vi.fn().mockReturnValue(of({
      alunos: { ativos: 2, inativos: 1, cancelados: 0 },
      matriculas: { PENDENTE: 0, ATIVA: 1, VENCIDA: 1, SUSPENSA: 0, CANCELADA: 1 },
      inadimplentes: 1, cobrancas: { pendentes: { qtd: 1, valor: 150 }, atrasadas: { qtd: 2, valor: 300 } },
      recebidosNoMes: { qtd: 1, valor: 150 }, checkinsHoje: 1, frequencia30Dias: [],
    })),
    financeiro: vi.fn().mockReturnValue(of({
      de: '2026-11-01', ate: '2026-11-23',
      recebidos: { qtd: 2, valor: 300, porForma: [{ forma: 'PIX', qtd: 2, valor: 300 }], porDia: [{ data: '2026-11-05', valor: 300 }] },
      pendentes: { qtd: 1, valor: 150 }, atrasadas: { qtd: 2, valor: 300 },
    })),
    frequencia: vi.fn().mockImplementation((agrupar: Agrupamento) => of({
      ...VAZIO, agrupar,
      linhas: agrupar === 'horario'
        ? [{ horarioId: 'h1', diaSemana: 1, inicio: '07:00', fim: '08:00', tipo: 'Gi — manhã', aulas: 5, presencas: 37,
            mediaPorAula: 7.4, pontualidadePct: 81.1 },
          { horarioId: null, diaSemana: null, inicio: null, fim: null, tipo: 'Sem aula (livre)', aulas: null, presencas: 3,
            mediaPorAula: null, pontualidadePct: null }]
        : [],
    })),
    ...sobrescrever,
  };
}

function montar(fake: ReturnType<typeof api>) {
  TestBed.configureTestingModule({ imports: [Relatorios], providers: [{ provide: RelatoriosApi, useValue: fake }] });
  const fixture = TestBed.createComponent(Relatorios);
  fixture.detectChanges();
  return fixture;
}

describe('Relatorios', () => {
  it('carregaOsQuatroAgrupamentosDeFrequenciaComOPeriodo', () => {
    const fake = api();
    const fixture = montar(fake);
    fixture.componentInstance.filtrar('2026-11-01', '2026-11-23');

    const periodo = { de: '2026-11-01', ate: '2026-11-23' };
    for (const agrupar of ['dia', 'aluno', 'horario', 'professor']) {
      expect(fake.frequencia).toHaveBeenCalledWith(agrupar, periodo, ...(agrupar === 'aluno' ? [0, 20] : []));
    }
    expect(fake.financeiro).toHaveBeenLastCalledWith(periodo);
  });

  it('periodoInvalidoMostraAMensagemDoProblema', () => {
    const erro = new HttpErrorResponse({ status: 400,
      error: { codigo: 'PERIODO_INVALIDO', detail: 'O período pode ter no máximo 366 dias' } });
    const fixture = montar(api({ financeiro: vi.fn().mockReturnValue(throwError(() => erro)) }));
    fixture.componentInstance.filtrar('2025-01-01', '2026-11-23');
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('O período pode ter no máximo 366 dias');
  });

  it('pontualidadeNulaApareceComoTraco', () => {
    const fixture = montar(api());
    fixture.componentInstance.aba.set(3);
    fixture.detectChanges();
    const linha = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('tr'))
      .find((tr) => tr.textContent?.includes('Sem aula (livre)'));
    expect(linha?.textContent).toContain('—');
    const gi = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('tr'))
      .find((tr) => tr.textContent?.includes('Gi — manhã'));
    expect(gi?.textContent).toContain('7,4');
    expect(gi?.textContent).toContain('81,1%');
  });
});
