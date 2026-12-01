import { Component, computed, input } from '@angular/core';

/**
 * A ponta da faixa preta: corpo grafite, ponteira vermelha e até 4 graus brancos. Logo do LocGym e indicador de
 * progresso (meta de treinos do mês).
 */
@Component({
  selector: 'app-ponteira',
  template: `
    <span class="faixa" role="img" [attr.aria-label]="rotulo()" [style.height.px]="altura()">
      <span class="ponta" [style.flex-basis.%]="destaque() * 100">
        @for (g of lista(); track $index) { <span class="grau"></span> }
      </span>
    </span>
  `,
  styles: `
    :host { display: block; }
    .faixa { display: flex; justify-content: flex-end; background: var(--ponteira-corpo, var(--faixa, #1b1c21)); border-radius: 2px;
      overflow: hidden; width: 100%; box-shadow: inset 0 0 0 1px rgba(255, 255, 255, .08); }
    .ponta { display: flex; justify-content: flex-end; gap: 12%; padding: 0 6%; background: var(--ponteira, #c8102e);
      min-width: 0; }
    .grau { width: 9%; min-width: 3px; max-width: 7px; background: #fff; }
  `,
})
export class Ponteira {
  /** 0 a 4 (fora disso é limitado). */
  readonly graus = input(0);
  /** Quanto da faixa é ponteira (0 a 1). */
  readonly destaque = input(0.34);
  readonly altura = input(12);

  protected readonly limitado = computed(() => Math.max(0, Math.min(4, Math.trunc(this.graus()))));
  protected readonly lista = computed(() => Array.from({ length: this.limitado() }));
  protected readonly rotulo = computed(() => `${this.limitado()} de 4 graus`);
}
