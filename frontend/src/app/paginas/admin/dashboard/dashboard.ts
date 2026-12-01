import { Component, computed, inject, signal } from '@angular/core';
import { CartaoIndicador } from '../../../componentes/cartao-indicador/cartao-indicador';
import { GraficoBarras } from '../../../componentes/grafico-barras/grafico-barras';
import { mensagemDeErro } from '../../../core/api/erros';
import { Indicadores, RelatoriosApi } from '../../../core/api/relatorios';
import { formatarMoeda } from '../rotulos';

/** Página inicial do painel: indicadores de hoje e frequência dos últimos 30 dias. */
@Component({
  selector: 'app-dashboard',
  imports: [CartaoIndicador, GraficoBarras],
  template: `
    <h1>Dashboard</h1>
    @if (dados(); as d) {
      <div class="cartoes">
        <app-cartao-indicador titulo="Alunos ativos" [valor]="d.alunos.ativos"
          [detalhe]="d.alunos.inativos + ' inativos'" link="/admin/alunos" />
        <app-cartao-indicador titulo="Matrículas ativas" [valor]="d.matriculas.ATIVA"
          [detalhe]="d.matriculas.VENCIDA + ' vencidas · ' + d.matriculas.PENDENTE + ' pendentes'" link="/admin/matriculas" />
        <app-cartao-indicador titulo="Inadimplentes" [valor]="d.inadimplentes" [alerta]="d.inadimplentes > 0"
          [detalhe]="moeda(d.cobrancas.atrasadas.valor) + ' em atraso'" link="/admin/inadimplencia" />
        <app-cartao-indicador titulo="Recebido no mês" [valor]="moeda(d.recebidosNoMes.valor)"
          [detalhe]="d.recebidosNoMes.qtd + ' pagamentos'" link="/admin/relatorios" />
        <app-cartao-indicador titulo="A receber" [valor]="moeda(d.cobrancas.pendentes.valor)"
          [detalhe]="d.cobrancas.pendentes.qtd + ' cobranças pendentes'" link="/admin/cobrancas" />
        <app-cartao-indicador titulo="Check-ins hoje" [valor]="d.checkinsHoje" link="/admin/frequencia" />
      </div>
      <section class="grafico">
        <h2>Frequência — últimos 30 dias</h2>
        <app-grafico-barras titulo="Check-ins por dia nos últimos 30 dias" [dados]="serie()" />
      </section>
    } @else if (erro()) {
      <p class="erro" role="alert">{{ erro() }}</p>
    } @else {
      <p>Carregando…</p>
    }
  `,
  styles: `
    .cartoes { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 16px; }
    .grafico { margin-top: 24px; max-width: 900px; }
    .erro { color: var(--alerta-texto); }
  `,
})
export class Dashboard {
  private readonly api = inject(RelatoriosApi);
  protected readonly moeda = formatarMoeda;
  readonly dados = signal<Indicadores | null>(null);
  readonly erro = signal<string | null>(null);
  readonly serie = computed(() => (this.dados()?.frequencia30Dias ?? [])
    .map((p) => ({ rotulo: `${p.data.slice(8, 10)}/${p.data.slice(5, 7)}`, valor: p.total })));

  constructor() {
    this.api.indicadores().subscribe({
      next: (d) => this.dados.set(d),
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar os indicadores.')),
    });
  }
}
