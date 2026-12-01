import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, EMPTY, Observable, Subject, switchMap } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { CartaoIndicador } from '../../../componentes/cartao-indicador/cartao-indicador';
import { GraficoBarras, ItemGrafico } from '../../../componentes/grafico-barras/grafico-barras';
import { mensagemDeErro } from '../../../core/api/erros';
import { StatusMatricula } from '../../../core/api/financeiro';
import {
  Agrupamento, AlunoEmRisco, FiltroPeriodo, Indicadores, RelatorioFinanceiro, RelatorioFrequencia, RelatoriosApi, ResumoDoMes,
} from '../../../core/api/relatorios';
import { Downloads } from '../../../core/arquivos/downloads';
import { formatarData, formatarMoeda, ROTULO_DIA_SEMANA, ROTULO_FORMA, ROTULO_MATRICULA } from '../rotulos';

const TAMANHO_ALUNOS = 20;
const STATUS_MATRICULA: StatusMatricula[] = ['ATIVA', 'PENDENTE', 'VENCIDA', 'SUSPENSA', 'CANCELADA'];

/**
 * Relatórios da academia (spec §14): alunos e matrículas (situação atual), financeiro e frequência por período.
 * Período vazio = padrão do servidor (financeiro: mês corrente; frequência: últimos 30 dias).
 */
@Component({
  selector: 'app-relatorios',
  imports: [MatButtonModule, MatFormFieldModule, MatInputModule, CartaoIndicador, GraficoBarras],
  template: `
    <h1>Relatórios</h1>
    <form class="filtros" (submit)="$event.preventDefault(); filtrar(de.value, ate.value)">
      <mat-form-field><mat-label>De</mat-label><input matInput type="date" #de></mat-form-field>
      <mat-form-field><mat-label>Até</mat-label><input matInput type="date" #ate></mat-form-field>
      <button mat-flat-button type="submit">Aplicar período</button>
    </form>
    @if (erro()) { <p class="erro" role="alert">{{ erro() }}</p> }

    <div class="abas" role="tablist">
      @for (r of rotulosAbas; track $index) {
        <button mat-button role="tab" [attr.aria-selected]="aba() === $index" [class.ativa]="aba() === $index"
                (click)="aba.set($index)">{{ r }}</button>
      }
    </div>

    @switch (aba()) {
      @case (0) {
        @if (indicadores(); as i) {
          <p class="nota">Situação atual, pelo status do aluno.</p>
          <app-grafico-barras titulo="Alunos por status" orientacao="horizontal" [dados]="[
            { rotulo: 'Ativos', valor: i.alunos.ativos }, { rotulo: 'Inativos', valor: i.alunos.inativos },
            { rotulo: 'Cancelados', valor: i.alunos.cancelados }]" />
          <p class="nota">Inadimplentes: <strong>{{ i.inadimplentes }}</strong></p>
        }
      }
      @case (1) {
        @if (indicadores()) {
          <p class="nota">Situação atual das matrículas.</p>
          <app-grafico-barras titulo="Matrículas por status" orientacao="horizontal" [dados]="matriculas()" />
        }
      }
      @case (2) {
        @if (financeiro(); as f) {
          <p class="nota">Recebidos de {{ data(f.de) }} a {{ data(f.ate) }}; pendentes e atrasadas são a situação atual.</p>
          <div class="cartoes">
            <app-cartao-indicador titulo="Recebido no período" [valor]="moeda(f.recebidos.valor)" [detalhe]="f.recebidos.qtd + ' pagamentos'" />
            <app-cartao-indicador titulo="Pendentes" [valor]="moeda(f.pendentes.valor)" [detalhe]="f.pendentes.qtd + ' cobranças'" />
            <app-cartao-indicador titulo="Atrasadas" [valor]="moeda(f.atrasadas.valor)" [detalhe]="f.atrasadas.qtd + ' cobranças'"
              [alerta]="f.atrasadas.qtd > 0" />
          </div>
          <h2>Recebido por dia</h2>
          <app-grafico-barras titulo="Valor recebido por dia" [dados]="recebidoPorDia()" [formato]="moeda" />
          <button mat-stroked-button (click)="exportarRecebimentos()">Exportar recebimentos (CSV)</button>
          <h2>Por forma de pagamento</h2>
          <table class="tabela">
            <thead><tr><th>Forma</th><th class="num">Pagamentos</th><th class="num">Valor</th></tr></thead>
            <tbody>
              @for (p of f.recebidos.porForma; track p.forma) {
                <tr><td>{{ forma[p.forma] }}</td><td class="num">{{ p.qtd }}</td><td class="num">{{ moeda(p.valor) }}</td></tr>
              } @empty { <tr><td colspan="3">Nenhum pagamento no período.</td></tr> }
            </tbody>
          </table>
        }
      }
      @case (3) {
        @if (porDia(); as d) {
          <p class="nota">{{ data(d.de) }} a {{ data(d.ate) }} · <strong>{{ d.resumo.total }}</strong> presenças
            ({{ d.resumo.livres }} livres) · pontualidade {{ pct(d.resumo.pontualidadePct) }}</p>
          <app-grafico-barras titulo="Presenças por dia" [dados]="presencasPorDia()" />
        }
        <div class="exportar">Exportar CSV:
          <button mat-button (click)="exportarFrequencia('dia')">por dia</button>
          <button mat-button (click)="exportarFrequencia('aluno')">por aluno</button>
          <button mat-button (click)="exportarFrequencia('horario')">por horário</button>
          <button mat-button (click)="exportarFrequencia('professor')">por professor</button>
        </div>
        <h2>Por horário</h2>
        <table class="tabela">
          <thead><tr><th>Horário</th><th class="num">Aulas</th><th class="num">Presenças</th><th class="num">Média/aula</th>
            <th class="num">Pontualidade</th></tr></thead>
          <tbody>
            @for (h of porHorario()?.linhas ?? []; track $index) {
              <tr><td>{{ h.diaSemana ? diaSemana[h.diaSemana] + ' ' + h.inicio + ' · ' : '' }}{{ h.tipo }}</td>
                <td class="num">{{ h.aulas ?? '—' }}</td><td class="num">{{ h.presencas }}</td>
                <td class="num">{{ num(h.mediaPorAula) }}</td><td class="num">{{ pct(h.pontualidadePct) }}</td></tr>
            } @empty { <tr><td colspan="5">Sem presenças no período.</td></tr> }
          </tbody>
        </table>
        <h2>Por professor</h2>
        <table class="tabela">
          <thead><tr><th>Professor</th><th class="num">Aulas</th><th class="num">Presenças</th><th class="num">Média/aula</th>
            <th class="num">Pontualidade</th></tr></thead>
          <tbody>
            @for (p of porProfessor()?.linhas ?? []; track p.professorId) {
              <tr><td>{{ p.nome }}</td><td class="num">{{ p.aulas }}</td><td class="num">{{ p.presencas }}</td>
                <td class="num">{{ num(p.mediaPorAula) }}</td><td class="num">{{ pct(p.pontualidadePct) }}</td></tr>
            } @empty { <tr><td colspan="5">Sem aulas no período.</td></tr> }
          </tbody>
        </table>
        <h2>Por aluno</h2>
        <table class="tabela">
          <thead><tr><th>Aluno</th><th class="num">Presenças</th><th class="num">Em aulas</th><th class="num">Pontuais</th>
            <th>Último check-in</th></tr></thead>
          <tbody>
            @for (a of porAluno()?.linhas ?? []; track a.alunoId) {
              <tr><td>{{ a.nome }}</td><td class="num">{{ a.total }}</td><td class="num">{{ a.comAula }}</td>
                <td class="num">{{ a.pontuais }}</td><td>{{ data(a.ultimoCheckin) }}</td></tr>
            } @empty { <tr><td colspan="5">Sem presenças no período.</td></tr> }
          </tbody>
        </table>
        @if (porAluno(); as a) {
          @if (a.total > a.tamanho) {
            <div class="paginacao">
              <button mat-button (click)="paginaAlunos(a.pagina - 1)" [disabled]="a.pagina === 0">Anterior</button>
              <span>{{ a.pagina + 1 }} de {{ paginasAlunos() }}</span>
              <button mat-button (click)="paginaAlunos(a.pagina + 1)" [disabled]="a.pagina + 1 >= paginasAlunos()">Próxima</button>
            </div>
          }
        }
      }
      @case (4) {
        <p class="nota">Alunos ativos, com matrícula ativa, que não treinam há pelo menos
          <select class="dias" (change)="diasEvasao(+$any($event.target).value)" aria-label="Dias sem treinar">
            @for (d of opcoesEvasao; track d) { <option [value]="d" [selected]="d === dias()">{{ d }}</option> }
          </select> dias. Um bom momento para um contato.</p>
        <table class="tabela">
          <thead><tr><th>Aluno</th><th>Telefone</th><th>Plano</th><th>Último treino</th><th class="num">Sem treinar</th></tr></thead>
          <tbody>
            @for (a of evasao(); track a.alunoId) {
              <tr><td>{{ a.nome }}</td><td>{{ a.telefone }}</td><td>{{ a.plano }}</td>
                <td>{{ a.ultimoCheckin ? data(a.ultimoCheckin) : 'Nunca treinou' }}</td>
                <td class="num">{{ a.diasSemTreinar }} {{ a.diasSemTreinar === 1 ? 'dia' : 'dias' }}</td></tr>
            } @empty { <tr><td colspan="5">Ninguém em risco: todos treinaram no período.</td></tr> }
          </tbody>
        </table>
      }
      @case (5) {
        <p class="nota">Os últimos 12 meses. Cancelamentos contam a data em que a matrícula foi cancelada.</p>
        <app-grafico-barras titulo="Recebido por mês" [dados]="recebidoPorMes()" [formato]="moeda" />
        <table class="tabela mensal">
          <thead><tr><th>Mês</th><th class="num">Recebido</th><th class="num">Pagamentos</th><th class="num">Check-ins</th>
            <th class="num">Novas matrículas</th><th class="num">Cancelamentos</th></tr></thead>
          <tbody>
            @for (m of mensal(); track m.mes) {
              <tr><td>{{ mes(m.mes) }}</td><td class="num">{{ moeda(m.recebidos.valor) }}</td><td class="num">{{ m.recebidos.qtd }}</td>
                <td class="num">{{ m.checkins }}</td><td class="num">{{ m.novasMatriculas }}</td><td class="num">{{ m.cancelamentos }}</td></tr>
            }
          </tbody>
        </table>
      }
    }
  `,
  styleUrl: '../listas.scss',
  styles: `
    .abas { display: flex; gap: 4px; border-bottom: 1px solid rgba(0, 0, 0, .12); margin: 8px 0 16px; flex-wrap: wrap; }
    .abas .ativa { border-bottom: 2px solid currentColor; border-radius: 0; font-weight: 600; }
    .cartoes { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 16px; }
    .tabela { border-collapse: collapse; max-width: 900px; }
    .tabela th, .tabela td { text-align: left; padding: 8px; border-bottom: 1px solid rgba(0, 0, 0, .08); }
    .tabela .num { text-align: right; font-variant-numeric: tabular-nums; }
    .nota { opacity: .8; }
    .exportar { margin: 8px 0; display: flex; gap: 4px; align-items: center; flex-wrap: wrap; }
    .dias { font: inherit; }
    app-grafico-barras { max-width: 900px; }
  `,
})
export class Relatorios {
  private readonly api = inject(RelatoriosApi);
  private readonly downloads = inject(Downloads);

  protected readonly rotulosAbas = ['Alunos', 'Matrículas', 'Financeiro', 'Frequência', 'Evasão', 'Mensal'];
  protected readonly opcoesEvasao = [7, 14, 30, 60];
  protected readonly data = formatarData;
  protected readonly moeda = formatarMoeda;
  protected readonly forma = ROTULO_FORMA;
  protected readonly diaSemana = ROTULO_DIA_SEMANA;

  private readonly periodo$ = new Subject<FiltroPeriodo>();
  private readonly alunos$ = new Subject<{ periodo: FiltroPeriodo; pagina: number }>();
  private readonly evasao$ = new Subject<number>();

  readonly aba = signal(0);
  readonly periodo = signal<FiltroPeriodo>({});
  readonly erro = signal<string | null>(null);
  readonly indicadores = signal<Indicadores | null>(null);
  readonly financeiro = signal<RelatorioFinanceiro | null>(null);
  readonly porDia = signal<RelatorioFrequencia<'dia'> | null>(null);
  readonly porAluno = signal<RelatorioFrequencia<'aluno'> | null>(null);
  readonly porHorario = signal<RelatorioFrequencia<'horario'> | null>(null);
  readonly porProfessor = signal<RelatorioFrequencia<'professor'> | null>(null);
  readonly dias = signal(14);
  readonly evasao = signal<AlunoEmRisco[]>([]);
  readonly mensal = signal<ResumoDoMes[]>([]);
  readonly recebidoPorMes = computed<ItemGrafico[]>(() => this.mensal().map((m) => ({ rotulo: this.mes(m.mes), valor: m.recebidos.valor })));

  readonly matriculas = computed<ItemGrafico[]>(() => {
    const m = this.indicadores()?.matriculas;
    return m ? STATUS_MATRICULA.map((s) => ({ rotulo: ROTULO_MATRICULA[s], valor: m[s] })) : [];
  });
  readonly recebidoPorDia = computed<ItemGrafico[]>(() => (this.financeiro()?.recebidos.porDia ?? [])
    .map((d) => ({ rotulo: formatarData(d.data).slice(0, 5), valor: d.valor })));
  readonly presencasPorDia = computed<ItemGrafico[]>(() => (this.porDia()?.linhas ?? [])
    .map((d) => ({ rotulo: formatarData(d.data).slice(0, 5), valor: d.total })));
  readonly paginasAlunos = computed(() => {
    const a = this.porAluno();
    return a && a.tamanho > 0 ? Math.max(1, Math.ceil(a.total / a.tamanho)) : 1;
  });

  constructor() {
    // um fluxo por bloco: um novo período cancela a resposta pendente do anterior (switchMap) e um erro
    // limpa só aquele bloco
    this.ligar(this.periodo$, (p) => this.api.financeiro(p), this.financeiro);
    this.ligar(this.periodo$, (p) => this.api.frequencia('dia', p), this.porDia);
    this.ligar(this.periodo$, (p) => this.api.frequencia('horario', p), this.porHorario);
    this.ligar(this.periodo$, (p) => this.api.frequencia('professor', p), this.porProfessor);
    this.ligar(this.evasao$, (d) => this.api.evasao(d), { set: (v) => this.evasao.set(v ?? []) });
    this.ligar(this.alunos$, (a) => this.api.frequencia('aluno', a.periodo, a.pagina, TAMANHO_ALUNOS), this.porAluno);
    this.api.indicadores().subscribe({ next: (i) => this.indicadores.set(i), error: (e) => this.falhou(e) });
    this.api.mensal().subscribe({ next: (m) => this.mensal.set(m), error: (e) => this.falhou(e) });
    this.diasEvasao(14);
    this.carregarPeriodo();
  }

  filtrar(de: string, ate: string): void {
    this.periodo.set({ de: de || null, ate: ate || null });
    this.carregarPeriodo();
  }

  paginaAlunos(pagina: number): void {
    this.alunos$.next({ periodo: this.periodo(), pagina });
  }

  num(valor: number | null): string {
    return valor === null || valor === undefined ? '—' : valor.toLocaleString('pt-BR');
  }

  diasEvasao(dias: number): void {
    this.dias.set(dias);
    this.evasao$.next(dias);
  }

  exportarFrequencia(agrupar: Agrupamento): void {
    this.baixar(this.api.baixarCsv('frequencia', { agrupar, ...this.periodo() }));
  }

  exportarRecebimentos(): void {
    this.baixar(this.api.baixarCsv('recebimentos', this.periodo()));
  }

  /** "2026-11" → "11/2026". */
  mes(aaaaMm: string): string {
    return `${aaaaMm.slice(5, 7)}/${aaaaMm.slice(0, 4)}`;
  }

  pct(valor: number | null): string {
    return valor === null || valor === undefined ? '—' : `${valor.toLocaleString('pt-BR')}%`;
  }

  private carregarPeriodo(): void {
    this.erro.set(null);
    this.periodo$.next(this.periodo());
    this.paginaAlunos(0);
  }

  private ligar<E, R>(entrada: Subject<E>, buscar: (e: E) => Observable<R>, destino: { set(v: R | null): void }): void {
    entrada.pipe(
      switchMap((e) => buscar(e).pipe(catchError((erro) => {
        destino.set(null);
        this.falhou(erro);
        return EMPTY;
      }))),
      takeUntilDestroyed(),
    ).subscribe((r) => destino.set(r));
  }

  private baixar(arquivo: ReturnType<RelatoriosApi['baixarCsv']>): void {
    arquivo.subscribe({ next: (a) => this.downloads.salvar(a.conteudo, a.nome), error: (e) => this.falhou(e) });
  }

  private falhou(e: unknown): void {
    this.erro.set(mensagemDeErro(e, 'Não foi possível carregar os relatórios.'));
  }
}
