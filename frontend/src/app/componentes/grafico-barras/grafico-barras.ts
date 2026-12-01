import { Component, computed, input } from '@angular/core';

export interface ItemGrafico { rotulo: string; valor: number }

const ALTURA = 100;
const LARGURA_BARRA = 10;
const ESPACO = 2;

/**
 * Gráfico de barras em SVG/CSS, sem biblioteca (ADR-026). Vertical para séries por dia; horizontal para rankings
 * e contagens por status. Cada barra tem aria-label e os dados também vão numa tabela visível só a leitores de tela.
 */
@Component({
  selector: 'app-grafico-barras',
  template: `
    @if (dados().length === 0) {
      <p class="vazio">Sem dados no período</p>
    } @else if (orientacao() === 'vertical') {
      <svg [attr.viewBox]="'0 0 ' + larguraTotal() + ' ' + altura" preserveAspectRatio="none" role="img"
           [attr.aria-label]="titulo()" class="vertical">
        @for (b of barras(); track $index) {
          <rect class="barra" [attr.x]="b.x" [attr.y]="altura - b.altura" [attr.width]="larguraBarra"
                [attr.height]="b.altura" [attr.aria-label]="b.rotulo + ': ' + b.texto">
            <title>{{ b.rotulo }}: {{ b.texto }}</title>
          </rect>
        }
      </svg>
      <div class="eixo" aria-hidden="true">
        <span>{{ dados()[0].rotulo }}</span><span>{{ dados()[dados().length - 1].rotulo }}</span>
      </div>
    } @else {
      <div class="horizontal">
        @for (b of barras(); track $index) {
          <div class="linha">
            <span class="rotulo">{{ b.rotulo }}</span>
            <span class="trilho"><span class="preenchimento" [style.width]="b.pct + '%'"
                  [attr.aria-label]="b.rotulo + ': ' + b.texto"></span></span>
            <span class="valor">{{ b.texto }}</span>
          </div>
        }
      </div>
    }
    @if (dados().length > 0) {
      <table class="so-leitor">
        <caption>{{ titulo() }}</caption>
        <tbody>
          @for (b of barras(); track $index) { <tr><th scope="row">{{ b.rotulo }}</th><td>{{ b.texto }}</td></tr> }
        </tbody>
      </table>
    }
  `,
  styles: `
    :host { display: block; }
    .vazio { color: var(--mat-sys-on-surface-variant, #666); margin: 16px 0; }
    svg.vertical { width: 100%; height: 160px; display: block; }
    .barra { fill: var(--mat-sys-tertiary, #1d3f8f); }
    .eixo { display: flex; justify-content: space-between; font-size: 12px; opacity: .7; }
    .horizontal { display: grid; gap: 6px; }
    .linha { display: grid; grid-template-columns: minmax(90px, 30%) 1fr auto; gap: 8px; align-items: center; }
    .rotulo { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .trilho { background: var(--mat-sys-surface-container, #eee); border-radius: 4px; height: 12px; }
    .preenchimento { display: block; height: 100%; border-radius: 4px; background: var(--mat-sys-tertiary, #1d3f8f); }
    .valor { font-variant-numeric: tabular-nums; }
    .so-leitor { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class GraficoBarras {
  readonly dados = input.required<ItemGrafico[]>();
  readonly titulo = input.required<string>();
  readonly orientacao = input<'vertical' | 'horizontal'>('vertical');
  readonly formato = input<(v: number) => string>((v) => String(v));

  protected readonly altura = ALTURA;
  protected readonly larguraBarra = LARGURA_BARRA;
  protected readonly larguraTotal = computed(() => this.dados().length * (LARGURA_BARRA + ESPACO));

  protected readonly barras = computed(() => {
    const maior = Math.max(0, ...this.dados().map((d) => d.valor));
    const formato = this.formato();
    return this.dados().map((d, i) => {
      const fracao = maior > 0 ? d.valor / maior : 0;
      return {
        rotulo: d.rotulo,
        texto: formato(d.valor),
        x: i * (LARGURA_BARRA + ESPACO),
        altura: fracao * ALTURA,
        pct: Math.round(fracao * 100),
      };
    });
  });
}
