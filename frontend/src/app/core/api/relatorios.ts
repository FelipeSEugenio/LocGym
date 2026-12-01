import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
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
  frequencia<A extends Agrupamento>(agrupar: A, periodo: FiltroPeriodo = {}, pagina?: number,
                                    tamanho?: number): Observable<RelatorioFrequencia<A>> {
    return this.http.get<RelatorioFrequencia<A>>('/api/v1/relatorios/frequencia',
      { params: parametros({ agrupar, ...periodo, pagina, tamanho }) });
  }
}
