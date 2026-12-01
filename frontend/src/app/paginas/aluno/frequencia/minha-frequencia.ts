import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { mensagemDeErro } from '../../../core/api/erros';
import { MeuCheckin, MeusCheckins, PortalApi } from '../../../core/api/portal';
import { hojeEmSaoPaulo, somarDias } from '../../../core/tempo/hoje';
import { formatarData, ROTULO_PONTUALIDADE } from '../../admin/rotulos';

const TAMANHO = 20;

/** Histórico de frequência do aluno, com filtro de período (padrão: últimos 30 dias). */
@Component({
  selector: 'app-minha-frequencia',
  imports: [MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2>Frequência</h2>
    <form class="filtro" (submit)="$event.preventDefault(); filtrar(de.value, ate.value)">
      <mat-form-field><mat-label>De</mat-label><input matInput type="date" #de [value]="periodo().de"></mat-form-field>
      <mat-form-field><mat-label>Até</mat-label><input matInput type="date" #ate [value]="periodo().ate"></mat-form-field>
      <button mat-stroked-button type="submit">Filtrar</button>
    </form>
    @if (dados(); as d) {
      <p class="resumo"><strong>{{ d.resumo.total }} {{ d.resumo.total === 1 ? 'treino' : 'treinos' }}</strong>
        @if (pontualidade() !== null) { · {{ pontualidade() }}% pontual }</p>
      @if (itens().length === 0) {
        <p class="vazio">Nenhum treino registrado no período.</p>
      }
      <ul class="lista">
        @for (c of itens(); track $index) {
          <li><div><strong>{{ data(c.data) }}</strong> às {{ c.hora }}
            <div class="secundario">{{ descricao(c) }}</div></div>
            @if (c.pontualidade) {
              <span class="chip" [class]="'chip ' + (c.pontualidade === 'PONTUAL' ? 'ok' : 'atencao')">{{ rotuloPontualidade[c.pontualidade] }}</span>
            }</li>
        }
      </ul>
      @if (itens().length < d.total) {
        <button mat-button class="mais" (click)="carregarMais()">Carregar mais</button>
      }
    } @else if (erro()) {
      <p class="erro" role="alert">{{ erro() }}</p>
    }
  `,
  styleUrl: '../portal.scss',
  styles: `
    .filtro { display: flex; gap: 8px; flex-wrap: wrap; align-items: baseline; }
    .filtro mat-form-field { width: 160px; }
    .mais { width: 100%; margin-top: 8px; }
  `,
})
export class MinhaFrequencia {
  private readonly portal = inject(PortalApi);
  protected readonly data = formatarData;
  protected readonly rotuloPontualidade = ROTULO_PONTUALIDADE;

  readonly periodo = signal({ de: somarDias(hojeEmSaoPaulo(), -29), ate: hojeEmSaoPaulo() });
  readonly dados = signal<MeusCheckins | null>(null);
  readonly itens = signal<MeuCheckin[]>([]);
  readonly erro = signal<string | null>(null);
  readonly pontualidade = computed(() => {
    const r = this.dados()?.resumo;
    return r && r.comAula > 0 ? Math.round((r.pontuais * 100) / r.comAula) : null;
  });

  constructor() {
    this.buscar(0);
  }

  filtrar(de: string, ate: string): void {
    this.periodo.set({ de, ate });
    this.buscar(0);
  }

  carregarMais(): void {
    this.buscar((this.dados()?.pagina ?? 0) + 1);
  }

  descricao(c: MeuCheckin): string {
    if (!c.tipo) return 'Treino livre (sem aula na grade)';
    return `${c.tipo} · ${c.aulaInicio}` + (c.professorNome ? ` · ${c.professorNome}` : '');
  }

  private buscar(pagina: number): void {
    const { de, ate } = this.periodo();
    this.portal.checkins({ de, ate, pagina, tamanho: TAMANHO }).subscribe({
      next: (r) => {
        this.dados.set(r);
        this.itens.set(pagina === 0 ? r.itens : [...this.itens(), ...r.itens]);
        this.erro.set(null);
      },
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar sua frequência.')),
    });
  }
}
