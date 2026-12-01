import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { Agrupamento, RelatoriosApi } from '../../../core/api/relatorios';
import { Downloads } from '../../../core/arquivos/downloads';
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
    evasao: vi.fn().mockReturnValue(of([
      { alunoId: 'a1', nome: 'Bruno', telefone: '11988887777', plano: 'Mensal', ultimoCheckin: '2026-11-01', diasSemTreinar: 22 },
      { alunoId: 'a2', nome: 'Caio', telefone: '11977776666', plano: 'Mensal', ultimoCheckin: null, diasSemTreinar: 22 },
    ])),
    mensal: vi.fn().mockReturnValue(of(Array.from({ length: 12 }, (_, i) => ({
      mes: `2026-${String(i + 1).padStart(2, '0')}`, recebidos: { qtd: i, valor: i * 100 }, checkins: i * 10,
      novasMatriculas: 1, cancelamentos: 0 })))),
    baixarCsv: vi.fn().mockReturnValue(of({ nome: 'frequencia-aluno.csv', conteudo: new Blob(['x']) })),
    ...sobrescrever,
  };
}

const salvar = vi.fn();

function montar(fake: ReturnType<typeof api>) {
  salvar.mockClear();
  TestBed.configureTestingModule({ imports: [Relatorios], providers: [{ provide: RelatoriosApi, useValue: fake },
    { provide: Downloads, useValue: { salvar } }] });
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

  it('evasaoListaAlunosEDiasSemTreinar', () => {
    const fixture = montar(api());
    fixture.componentInstance.aba.set(4);
    fixture.detectChanges();
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Bruno');
    expect(texto).toContain('01/11/2026');
    expect(texto).toContain('Nunca treinou');
    expect(texto).toContain('22 dias');
  });

  it('seletorDeDiasMostraOLimiteEmUso', () => {
    const fixture = montar(api());
    fixture.componentInstance.aba.set(4);
    fixture.detectChanges();
    const select = (fixture.nativeElement as HTMLElement).querySelector('select.dias') as HTMLSelectElement;
    expect(select.value).toBe('14');
    expect(select.selectedOptions[0].textContent?.trim()).toBe('14');
  });

  it('evasaoComOutroLimiteRecarrega', () => {
    const fake = api();
    const fixture = montar(fake);
    fixture.componentInstance.diasEvasao(30);
    expect(fake.evasao).toHaveBeenLastCalledWith(30);
  });

  it('mensalMostraDozeMeses', () => {
    const fixture = montar(api());
    fixture.componentInstance.aba.set(5);
    fixture.detectChanges();
    const linhas = (fixture.nativeElement as HTMLElement).querySelectorAll('table.mensal tbody tr');
    expect(linhas).toHaveLength(12);
    expect(linhas[11].textContent).toContain('12/2026');
  });

  it('exportarCsvBaixaComOPeriodoEOAgrupamento', () => {
    const fake = api();
    const fixture = montar(fake);
    fixture.componentInstance.filtrar('2026-11-01', '2026-11-23');
    fixture.componentInstance.exportarFrequencia('aluno');
    expect(fake.baixarCsv).toHaveBeenCalledWith('frequencia', { agrupar: 'aluno', de: '2026-11-01', ate: '2026-11-23' });
    expect(salvar).toHaveBeenCalledWith(expect.any(Blob), 'frequencia-aluno.csv');
  });

  it('respostaAntigaEhDescartada', () => {
    const antiga = new Subject<unknown>();
    const nova = new Subject<unknown>();
    const fixture = montar(api({ financeiro: vi.fn().mockReturnValueOnce(antiga).mockReturnValueOnce(nova) }));
    fixture.componentInstance.filtrar('2026-11-01', '2026-11-23');
    nova.next({ de: '2026-11-01', ate: '2026-11-23', recebidos: { qtd: 0, valor: 0, porForma: [], porDia: [] },
      pendentes: { qtd: 0, valor: 0 }, atrasadas: { qtd: 0, valor: 0 } });
    antiga.next({ de: '2026-10-01', ate: '2026-10-31', recebidos: { qtd: 9, valor: 9, porForma: [], porDia: [] },
      pendentes: { qtd: 0, valor: 0 }, atrasadas: { qtd: 0, valor: 0 } });
    expect(fixture.componentInstance.financeiro()?.de).toBe('2026-11-01');
  });

  it('erroLimpaOBloco', () => {
    const erro = new HttpErrorResponse({ status: 400, error: { codigo: 'PERIODO_INVALIDO', detail: 'Período inválido' } });
    const fin = { de: '2026-11-01', ate: '2026-11-23', recebidos: { qtd: 0, valor: 0, porForma: [], porDia: [] },
      pendentes: { qtd: 0, valor: 0 }, atrasadas: { qtd: 0, valor: 0 } };
    const fixture = montar(api({ financeiro: vi.fn().mockReturnValueOnce(of(fin)).mockReturnValueOnce(throwError(() => erro)) }));
    expect(fixture.componentInstance.financeiro()).not.toBeNull();
    fixture.componentInstance.filtrar('2026-12-01', '2026-11-01');
    expect(fixture.componentInstance.financeiro()).toBeNull();
    expect(fixture.componentInstance.erro()).toBe('Período inválido');
  });

  it('evasaoDescartaRespostaAntigaELimpaNoErro', () => {
    const antiga = new Subject<unknown>();
    const fake = api({});
    const lista = [{ alunoId: 'a9', nome: 'Zeca', telefone: '1', plano: 'Mensal', ultimoCheckin: null, diasSemTreinar: 70 }];
    const evasao = vi.fn().mockReturnValueOnce(of([])).mockReturnValueOnce(antiga).mockReturnValueOnce(of(lista))
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    const fixture = montar({ ...fake, evasao });
    fixture.componentInstance.diasEvasao(7);
    fixture.componentInstance.diasEvasao(60);
    antiga.next([{ ...lista[0], nome: 'Antigo' }]);
    expect(fixture.componentInstance.evasao().map((a) => a.nome)).toEqual(['Zeca']);
    fixture.componentInstance.diasEvasao(30);
    expect(fixture.componentInstance.evasao()).toEqual([]);
  });
});
