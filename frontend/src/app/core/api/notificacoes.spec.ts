import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AvisosApi, NotificacoesApi } from './notificacoes';

describe('AvisosApi e NotificacoesApi', () => {
  let avisos: AvisosApi;
  let notificacoes: NotificacoesApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    avisos = TestBed.inject(AvisosApi);
    notificacoes = TestBed.inject(NotificacoesApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('avisosDoAlunoEMarcarLidos', () => {
    avisos.meus(1, 10).subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/eu/avisos');
    expect(req.request.params.get('pagina')).toBe('1');
    req.flush({});
    avisos.marcarLidos().subscribe();
    const lidos = http.expectOne('/api/v1/eu/avisos/lidos');
    expect(lidos.request.method).toBe('POST');
    lidos.flush({ marcados: 0 });
  });

  it('listarNotificacoesOmiteFiltrosVaziosEReenviar', () => {
    notificacoes.listar({ status: 'FALHOU', canal: null, pagina: 0, tamanho: 20 }).subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/notificacoes');
    expect(req.request.params.keys()).toEqual(['status', 'pagina', 'tamanho']);
    req.flush({});
    notificacoes.reenviar('n1').subscribe();
    const reenvio = http.expectOne('/api/v1/notificacoes/n1/reenviar');
    expect(reenvio.request.method).toBe('POST');
    reenvio.flush({});
  });
});
