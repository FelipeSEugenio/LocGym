import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { AlunosApi } from '../../../core/api/cadastros';
import { MinhasCobrancas, MinhasMatriculas, PortalApi } from '../../../core/api/portal';
import { InicioAluno } from './inicio-aluno';

const VIGENTE: MinhasMatriculas = {
  vigente: { id: 'm1', status: 'ATIVA', dataInicio: '2026-09-10', vigenteAte: '2026-12-10', planoNome: 'Mensal',
    valor: 180, periodicidade: 'MENSAL', suspensaDesde: null },
  anteriores: [],
};

function montar(matriculas: MinhasMatriculas, cobrancas: Partial<MinhasCobrancas>, treinosNoMes = 12,
                falhar = false) {
  TestBed.configureTestingModule({
    imports: [InicioAluno],
    providers: [provideRouter([]),
      { provide: AlunosApi, useValue: { meusDados: () => of({ nome: 'Ana Beatriz Souza' }) } },
      { provide: PortalApi, useValue: {
        matriculas: () => of(matriculas),
        cobrancas: () => of({ itens: [], pagina: 0, tamanho: 5, total: 0, ...cobrancas }),
        horarios: () => of([]),
        checkins: vi.fn(() => falhar ? throwError(() => new HttpErrorResponse({ status: 500 }))
          : of({ itens: [], pagina: 0, tamanho: 1, total: treinosNoMes, resumo: { total: treinosNoMes, comAula: 10, pontuais: 9 } })),
      } }],
  });
  const fixture = TestBed.createComponent(InicioAluno);
  fixture.detectChanges();
  return fixture.nativeElement as HTMLElement;
}

describe('InicioAluno', () => {
  it('mostraPlanoVencimentoTreinosEBotaoDoQr', () => {
    const el = montar(VIGENTE, { situacao: { tipo: 'EM_DIA', vencimentoMaisAntigo: null, diasDeAtraso: null, proxima: null } });
    const texto = el.textContent ?? '';
    expect(texto).toContain('Olá, Ana');
    expect(texto).toContain('Mensal');
    expect(texto).toContain('10/12/2026');
    expect(texto).toContain('Em dia');
    expect(texto).toContain('12');
    expect(el.querySelector('a[href="/meu-qr"], a[href$="meu-qr"]')).not.toBeNull();
  });

  it('atrasadoMostraDiasEValor', () => {
    const el = montar(VIGENTE, { situacao: { tipo: 'ATRASADO', vencimentoMaisAntigo: '2026-11-19', diasDeAtraso: 4,
      proxima: { id: 'c9', vencimento: '2026-11-19', valor: 180 } } });
    expect(el.textContent).toContain('Atrasado há 4 dias');
    expect(el.textContent).toMatch(/R\$\s180,00/);
  });

  it('semMatriculaOrientaProcurarARecepcao', () => {
    const el = montar({ vigente: null, anteriores: [] },
      { situacao: { tipo: 'EM_DIA', vencimentoMaisAntigo: null, diasDeAtraso: null, proxima: null } });
    expect(el.textContent).toContain('Você não tem matrícula ativa');
  });

  it('metaEmGrausDoMes', () => {
    const el = montar(VIGENTE, { situacao: { tipo: 'EM_DIA', vencimentoMaisAntigo: null, diasDeAtraso: null, proxima: null } }, 7);
    expect(el.querySelector('app-ponteira [role="img"]')?.getAttribute('aria-label')).toBe('2 de 4 graus');
    expect(el.textContent).toContain('Faltam 5 treinos');
  });

  it('metaCompletaComDozeTreinos', () => {
    const el = montar(VIGENTE, { situacao: { tipo: 'EM_DIA', vencimentoMaisAntigo: null, diasDeAtraso: null, proxima: null } }, 12);
    expect(el.textContent).toContain('Meta do mês completa');
  });

  it('erroAoCarregarMostraMensagem', () => {
    const el = montar(VIGENTE, { situacao: { tipo: 'EM_DIA', vencimentoMaisAntigo: null, diasDeAtraso: null, proxima: null } }, 0, true);
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Não foi possível carregar');
  });

  it('singularParaUmTreino', () => {
    const el = montar(VIGENTE, { situacao: { tipo: 'EM_DIA', vencimentoMaisAntigo: null, diasDeAtraso: null, proxima: null } }, 11);
    expect(el.textContent).toContain('Falta 1 treino para fechar o mês');
  });
});
