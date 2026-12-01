import { HttpClient, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { FormaPagamento, StatusMatricula } from './financeiro';
import { parametros } from './parametros';

export interface Contagem { qtd: number; valor: number }

export interface Indicadores {
  alunos: { ativos: number; inativos: number; cancelados: number };
  matriculas: Record<StatusMatricula, number>;
  inadimplentes: number;
  cobrancas: { pendentes: Contagem; atrasadas: Contagem };
  recebidosNoMes: Contagem;
  checkinsHoje: number;
  frequencia30Dias: { data: string; total: number }[];
}

export interface RelatorioFinanceiro {
  de: string;
  ate: string;
  recebidos: {
    qtd: number;
    valor: number;
    porForma: { forma: FormaPagamento; qtd: number; valor: number }[];
    porDia: { data: string; valor: number }[];
  };
  pendentes: Contagem;
  atrasadas: Contagem;
}

export type Agrupamento = 'dia' | 'aluno' | 'horario' | 'professor';

export interface LinhaDia { data: string; total: number; livres: number }
export interface LinhaAluno {
  alunoId: string; nome: string; total: number; comAula: number; pontuais: number; ultimoCheckin: string;
}
/** Linha livre: {@code horarioId}, dia, horas, aulas, média e pontualidade nulos. */
export interface LinhaHorario {
  horarioId: string | null; diaSemana: number | null; inicio: string | null; fim: string | null; tipo: string;
  aulas: number | null; presencas: number; mediaPorAula: number | null; pontualidadePct: number | null;
}
export interface LinhaProfessor {
  professorId: string; nome: string; aulas: number; presencas: number; mediaPorAula: number | null;
  pontualidadePct: number | null;
}

export interface LinhasPorAgrupamento { dia: LinhaDia; aluno: LinhaAluno; horario: LinhaHorario; professor: LinhaProfessor }

export interface RelatorioFrequencia<A extends Agrupamento> {
  de: string;
  ate: string;
  agrupar: A;
  resumo: { total: number; livres: number; pontualidadePct: number | null };
  linhas: LinhasPorAgrupamento[A][];
  pagina: number;
  tamanho: number;
  total: number;
}

export interface FiltroPeriodo { de?: string | null; ate?: string | null }

/** {@code ultimoCheckin} nulo = nunca treinou. */
export interface AlunoEmRisco {
  alunoId: string; nome: string; telefone: string; plano: string; ultimoCheckin: string | null; diasSemTreinar: number;
}

/** {@code mes} no formato AAAA-MM. */
export interface ResumoDoMes { mes: string; recebidos: Contagem; checkins: number; novasMatriculas: number; cancelamentos: number }

export interface ArquivoBaixado { nome: string; conteudo: Blob }

/** Dashboard e relatórios (perfil ADMIN). */
@Injectable({ providedIn: 'root' })
export class RelatoriosApi {
  private readonly http = inject(HttpClient);

  indicadores(): Observable<Indicadores> {
    return this.http.get<Indicadores>('/api/v1/relatorios/indicadores');
  }
  financeiro(periodo: FiltroPeriodo = {}): Observable<RelatorioFinanceiro> {
    return this.http.get<RelatorioFinanceiro>('/api/v1/relatorios/financeiro', { params: parametros(periodo) });
  }
  evasao(dias?: number): Observable<AlunoEmRisco[]> {
    return this.http.get<AlunoEmRisco[]>('/api/v1/relatorios/evasao', { params: parametros({ dias }) });
  }
  mensal(): Observable<ResumoDoMes[]> {
    return this.http.get<ResumoDoMes[]>('/api/v1/relatorios/mensal');
  }
  /** CSV para planilha; o nome vem do Content-Disposition do servidor. */
  baixarCsv(relatorio: 'frequencia' | 'recebimentos', filtro: FiltroPeriodo & { agrupar?: Agrupamento }):
    Observable<ArquivoBaixado> {
    return this.http.get(`/api/v1/relatorios/${relatorio}.csv`, { params: parametros(filtro), responseType: 'blob',
      observe: 'response' }).pipe(map((r: HttpResponse<Blob>) => ({
      nome: /filename="?([^";]+)"?/.exec(r.headers.get('Content-Disposition') ?? '')?.[1] ?? `${relatorio}.csv`,
      conteudo: r.body ?? new Blob([]),
    })));
  }
  frequencia<A extends Agrupamento>(agrupar: A, periodo: FiltroPeriodo = {}, pagina?: number,
                                    tamanho?: number): Observable<RelatorioFrequencia<A>> {
    return this.http.get<RelatorioFrequencia<A>>('/api/v1/relatorios/frequencia',
      { params: parametros({ agrupar, ...periodo, pagina, tamanho }) });
  }
}
