import { Component, inject, signal } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MinhasMatriculas, PortalApi } from '../../../core/api/portal';
import { COR_STATUS, formatarData, formatarMoeda, ROTULO_MATRICULA, ROTULO_PERIODICIDADE } from '../../admin/rotulos';

/** Matrícula vigente e histórico de matrículas canceladas. */
@Component({
  selector: 'app-meu-plano',
  imports: [MatCardModule],
  template: `
    <h2>Meu plano</h2>
    @if (dados(); as d) {
      @if (d.vigente; as v) {
        <mat-card appearance="outlined" class="cartao"><mat-card-content>
          <div class="linha-info"><strong>{{ v.planoNome }}</strong>
            <span class="chip" [class]="'chip ' + cor[v.status]">{{ rotulo[v.status] }}</span></div>
          <div class="linha-info"><span class="rotulo">Valor</span>
            <span>{{ moeda(v.valor) }} · {{ periodicidade[v.periodicidade] }}</span></div>
          <div class="linha-info"><span class="rotulo">Início</span><span>{{ data(v.dataInicio) }}</span></div>
          <div class="linha-info"><span class="rotulo">Vencimento</span><span>{{ data(v.vigenteAte) }}</span></div>
          @if (v.suspensaDesde) {
            <div class="linha-info"><span class="rotulo">Suspensa desde</span><span>{{ data(v.suspensaDesde) }}</span></div>
          }
        </mat-card-content></mat-card>
      } @else {
        <p class="vazio">Você não tem matrícula ativa. Fale com a recepção da academia.</p>
      }
      @if (d.anteriores.length > 0) {
        <h3>Histórico</h3>
        <ul class="lista">
          @for (a of d.anteriores; track a.id) {
            <li><div>{{ a.planoNome }}<div class="secundario">{{ data(a.dataInicio) }} a {{ data(a.vigenteAte) }}
              @if (a.motivo) { · {{ a.motivo }} }</div></div>
              <span class="chip" [class]="'chip ' + cor[a.status]">{{ rotulo[a.status] }}</span></li>
          }
        </ul>
      }
    } @else if (erro()) {
      <p class="erro" role="alert">Não foi possível carregar seu plano.</p>
    }
  `,
  styleUrl: '../portal.scss',
})
export class MeuPlano {
  private readonly portal = inject(PortalApi);
  protected readonly rotulo = ROTULO_MATRICULA;
  protected readonly cor = COR_STATUS;
  protected readonly periodicidade = ROTULO_PERIODICIDADE;
  protected readonly data = formatarData;
  protected readonly moeda = formatarMoeda;
  readonly dados = signal<MinhasMatriculas | null>(null);
  readonly erro = signal(false);

  constructor() {
    this.portal.matriculas().subscribe({ next: (m) => this.dados.set(m), error: () => this.erro.set(true) });
  }
}
