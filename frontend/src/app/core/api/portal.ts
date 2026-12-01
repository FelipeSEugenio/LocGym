import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { FormaPagamento, StatusCobranca, StatusMatricula } from './financeiro';
import { Origem, Pontualidade } from './frequencia';
import { Periodicidade } from './modelos';
import { parametros } from './parametros';

export interface MatriculaVigente {
  id: string;
  status: StatusMatricula;
  dataInicio: string;
  /** Primeiro dia não coberto: o vencimento exibido. */
  vigenteAte: string;
  planoNome: string;
  valor: number;
  periodicidade: Periodicidade;
  suspensaDesde: string | null;
}

export interface MatriculaAnterior {
  id: string;
  status: StatusMatricula;
  dataInicio: string;
  vigenteAte: string;
  planoNome: string;
  motivo: string | null;
}

export interface MinhasMatriculas { vigente: MatriculaVigente | null; anteriores: MatriculaAnterior[] }

export type TipoSituacao = 'EM_DIA' | 'PENDENTE' | 'ATRASADO';

export interface SituacaoFinanceira {
  tipo: TipoSituacao;
  vencimentoMaisAntigo: string | null;
  diasDeAtraso: number | null;
  /** A cobrança em aberto de menor vencimento: a que o "Pagar com PIX" quita. */
  proxima: { id: string; vencimento: string; valor: number } | null;
}

export interface MinhaCobranca {
  id: string;
  vencimento: string;
  periodoInicio: string;
  periodoFim: string;
  valor: number;
  status: StatusCobranca;
  dataPagamento: string | null;
  forma: FormaPagamento | null;
}

export interface MinhasCobrancas {
  situacao: SituacaoFinanceira;
  itens: MinhaCobranca[];
  pagina: number;
  tamanho: number;
  total: number;
}

/** {@code diaSemana} ISO (1 = segunda … 7 = domingo); horas "HH:mm". */
export interface HorarioPortal { diaSemana: number; inicio: string; fim: string; tipo: string; professorNome: string | null }

/** Livre: {@code tipo}, {@code aulaInicio}, {@code professorNome} e {@code pontualidade} nulos. */
export interface MeuCheckin {
  data: string;
  hora: string;
  tipo: string | null;
  aulaInicio: string | null;
  professorNome: string | null;
  origem: Origem;
  pontualidade: Pontualidade | null;
}

export interface MeusCheckins {
  itens: MeuCheckin[];
  pagina: number;
  tamanho: number;
  total: number;
  resumo: { total: number; comAula: number; pontuais: number };
}

export interface FiltroMeusCheckins { de?: string | null; ate?: string | null; pagina: number; tamanho: number }

/** PIX "copia e cola" gerado para uma cobrança; {@code simulavel} nos perfis de demonstração. */
export interface PixGerado { idExterno: string; copiaECola: string; valor: number; expiraEm: string; simulavel: boolean }

/** Portal do aluno (perfil ALUNO): sempre os dados do próprio usuário logado. */
@Injectable({ providedIn: 'root' })
export class PortalApi {
  private readonly http = inject(HttpClient);

  matriculas(): Observable<MinhasMatriculas> {
    return this.http.get<MinhasMatriculas>('/api/v1/eu/matriculas');
  }
  cobrancas(pagina = 0, tamanho = 20): Observable<MinhasCobrancas> {
    return this.http.get<MinhasCobrancas>('/api/v1/eu/cobrancas', { params: parametros({ pagina, tamanho }) });
  }
  horarios(): Observable<HorarioPortal[]> {
    return this.http.get<HorarioPortal[]>('/api/v1/eu/horarios');
  }
  gerarPix(cobrancaId: string): Observable<PixGerado> {
    return this.http.post<PixGerado>(`/api/v1/eu/cobrancas/${cobrancaId}/pix`, {});
  }
  /** Situação do próprio PIX (o diálogo consulta até ficar PAGO). */
  statusPix(idExterno: string): Observable<{ status: 'CRIADO' | 'PAGO' | 'EXPIRADO' }> {
    return this.http.get<{ status: 'CRIADO' | 'PAGO' | 'EXPIRADO' }>(`/api/v1/eu/pix/${idExterno}`);
  }
  simularPagamento(idExterno: string): Observable<{ resultado: string }> {
    return this.http.post<{ resultado: string }>(`/api/v1/eu/pix/${idExterno}/simular-pagamento`, {});
  }
  checkins(filtro: FiltroMeusCheckins): Observable<MeusCheckins> {
    return this.http.get<MeusCheckins>('/api/v1/eu/checkins', { params: parametros(filtro) });
  }
}
