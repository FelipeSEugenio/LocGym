import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PortalApi } from './portal';
import { RelatoriosApi } from './relatorios';

describe('PortalApi e RelatoriosApi', () => {
  let portal: PortalApi;
  let relatorios: RelatoriosApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    portal = TestBed.inject(PortalApi);
    relatorios = TestBed.inject(RelatoriosApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('portalUsaAsRotasDoAlunoLogado', () => {
    portal.matriculas().subscribe();
    http.expectOne('/api/v1/eu/matriculas').flush({ vigente: null, anteriores: [] });
    portal.horarios().subscribe();
    http.expectOne('/api/v1/eu/horarios').flush([]);
    portal.cobrancas(2, 10).subscribe();
    const cob = http.expectOne((r) => r.url === '/api/v1/eu/cobrancas');
    expect(cob.request.params.get('pagina')).toBe('2');
    expect(cob.request.params.get('tamanho')).toBe('10');
    cob.flush({});
  });

  it('checkinsDoAlunoOmitePeriodoVazio', () => {
    portal.checkins({ de: null, ate: '', pagina: 0, tamanho: 20 }).subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/eu/checkins');
    expect(req.request.params.keys()).toEqual(['pagina', 'tamanho']);
    req.flush({});
  });

  it('frequenciaEnviaAgrupamentoPeriodoEPaginacao', () => {
    relatorios.frequencia('aluno', { de: '2026-11-01', ate: '2026-11-23' }, 1, 20).subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/relatorios/frequencia');
    expect(req.request.params.get('agrupar')).toBe('aluno');
    expect(req.request.params.get('de')).toBe('2026-11-01');
    expect(req.request.params.get('ate')).toBe('2026-11-23');
    expect(req.request.params.get('pagina')).toBe('1');
    req.flush({});
  });

  it('financeiroSemPeriodoNaoEnviaParametros', () => {
    relatorios.financeiro().subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/relatorios/financeiro');
    expect(req.request.params.keys()).toEqual([]);
    req.flush({});
    relatorios.indicadores().subscribe();
    http.expectOne('/api/v1/relatorios/indicadores').flush({});
  });
});
