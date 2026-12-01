import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Pagina } from './modelos';
import { parametros } from './parametros';

export type TipoNotificacao = 'COBRANCA_GERADA' | 'COBRANCA_ATRASADA' | 'PAGAMENTO_CONFIRMADO' | 'MATRICULA_VENCIDA'
  | 'MATRICULA_RENOVADA' | 'CHECKIN_CONFIRMADO';
export type CanalNotificacao = 'IN_APP' | 'WHATSAPP';
export type StatusNotificacao = 'PENDENTE' | 'ENVIADA' | 'FALHOU' | 'DESCARTADA';

export interface Aviso { id: string; tipo: TipoNotificacao; mensagem: string; criadaEm: string; lida: boolean }
export interface MeusAvisos extends Pagina<Aviso> { naoLidos: number }

/** {@code destino} já vem mascarado pela API. */
export interface Notificacao {
  id: string;
  alunoId: string;
  alunoNome: string | null;
  tipo: TipoNotificacao;
  canal: CanalNotificacao;
  destino: string | null;
  mensagem: string;
  status: StatusNotificacao;
  tentativas: number;
  ultimoErro: string | null;
  criadaEm: string;
  enviadaEm: string | null;
  proximaTentativa: string | null;
}

export interface FiltroNotificacoes { status?: StatusNotificacao | null; canal?: CanalNotificacao | null; pagina: number; tamanho: number }

/** Avisos do próprio aluno (perfil ALUNO). */
@Injectable({ providedIn: 'root' })
export class AvisosApi {
  private readonly http = inject(HttpClient);

  meus(pagina = 0, tamanho = 20): Observable<MeusAvisos> {
    return this.http.get<MeusAvisos>('/api/v1/eu/avisos', { params: parametros({ pagina, tamanho }) });
  }
  marcarLidos(): Observable<{ marcados: number }> {
    return this.http.post<{ marcados: number }>('/api/v1/eu/avisos/lidos', {});
  }
}

/** Notificações da academia (perfil ADMIN). */
@Injectable({ providedIn: 'root' })
export class NotificacoesApi {
  private readonly http = inject(HttpClient);

  listar(filtro: FiltroNotificacoes): Observable<Pagina<Notificacao>> {
    return this.http.get<Pagina<Notificacao>>('/api/v1/notificacoes', { params: parametros(filtro) });
  }
  reenviar(id: string): Observable<Notificacao> {
    return this.http.post<Notificacao>(`/api/v1/notificacoes/${id}/reenviar`, {});
  }
}
