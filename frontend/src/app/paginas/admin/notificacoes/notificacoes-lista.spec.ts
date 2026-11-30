import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { Notificacao, NotificacoesApi } from '../../../core/api/notificacoes';
import { NotificacoesLista } from './notificacoes-lista';

const FALHOU: Notificacao = {
  id: 'n1', alunoId: 'a1', alunoNome: 'Ana Lima', tipo: 'COBRANCA_ATRASADA', canal: 'WHATSAPP',
  destino: '+55 11 •••••-4321', mensagem: 'Sua mensalidade venceu.', status: 'FALHOU', tentativas: 5,
  ultimoErro: 'WhatsApp 400', criadaEm: '2026-11-30T15:00:00Z', enviadaEm: null, proximaTentativa: null,
};
const ENVIADA: Notificacao = { ...FALHOU, id: 'n2', canal: 'IN_APP', destino: null, status: 'ENVIADA', ultimoErro: null };

describe('NotificacoesLista', () => {
  function montar() {
    const api = {
      listar: vi.fn(() => of({ itens: [FALHOU, ENVIADA], pagina: 0, tamanho: 20, total: 2 })),
      reenviar: vi.fn(() => of({ ...FALHOU, status: 'PENDENTE' })),
    };
    TestBed.configureTestingModule({ imports: [NotificacoesLista], providers: [{ provide: NotificacoesApi, useValue: api }] });
    const fixture = TestBed.createComponent(NotificacoesLista);
    fixture.detectChanges();
    return { api, comp: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
  }

  it('mostraCanalDestinoStatusEErro', () => {
    const { el } = montar();
    expect(el.textContent).toContain('Ana Lima');
    expect(el.textContent).toContain('+55 11 •••••-4321');
    expect(el.textContent).toContain('WhatsApp 400');
    const chips = Array.from(el.querySelectorAll('.chip')).map((c) => c.textContent?.trim());
    expect(chips).toEqual(['Falhou', 'Enviada']);
  });

  it('reenviarSoNasQueFalharamERecarrega', () => {
    const { el, api } = montar();
    const botoes = Array.from(el.querySelectorAll('button')).filter((b) => b.textContent?.trim() === 'Reenviar');
    expect(botoes).toHaveLength(1);
    botoes[0].click();
    expect(api.reenviar).toHaveBeenCalledWith('n1');
    expect(api.listar).toHaveBeenCalledTimes(2);
  });

  it('filtroDeStatusVaiParaAApi', () => {
    const { comp, api } = montar();
    comp.filtrar('FALHOU');
    expect(api.listar).toHaveBeenLastCalledWith({ status: 'FALHOU', canal: null, pagina: 0, tamanho: 20 });
  });
});
