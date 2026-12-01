import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Ponteira } from '../ponteira/ponteira';

/** Moldura das telas de entrada (login, cadastro, troca de senha): faixa grafite à esquerda, formulário à direita. */
@Component({
  selector: 'app-tela-entrada',
  imports: [Ponteira, RouterLink],
  template: `
    <div class="tela">
      <aside class="faixa">
        <a routerLink="/" class="marca"><app-ponteira [graus]="4" [altura]="10" class="logo" /> LocGym</a>
        <div><p class="titulo">{{ titulo() }}</p><p class="texto">{{ texto() }}</p></div>
        <app-ponteira [graus]="4" [altura]="16" [destaque]="0.4" />
      </aside>
      <main class="formulario"><ng-content /></main>
    </div>
  `,
  styles: `
    .tela { min-height: 100dvh; display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 6fr); }
    .faixa { --foco: #fff; --ponteira-corpo: #34363e; background: var(--faixa); color: #fff; padding: clamp(24px, 4vw, 48px); display: flex; flex-direction: column;
      justify-content: space-between; gap: 32px; }
    .marca { display: flex; align-items: center; gap: 10px; color: #fff; text-decoration: none;
      font: 800 22px/1 'Barlow Condensed', sans-serif; }
    .logo { width: 44px; }
    .titulo { font: 800 clamp(30px, 3.6vw, 46px)/1.04 'Barlow Condensed', sans-serif; margin: 0 0 12px; max-width: 14ch; }
    .texto { color: var(--faixa-texto); margin: 0; max-width: 40ch; }
    .formulario { display: grid; place-items: center; padding: 24px max(4vw, 16px); }
    @media (max-width: 760px) {
      .tela { grid-template-columns: minmax(0, 1fr); grid-template-rows: auto 1fr; }
      .faixa { gap: 16px; padding: 20px 16px; }
      .titulo { font-size: 28px; }
      .faixa app-ponteira:last-child { display: none; }
    }
  `,
})
export class TelaEntrada {
  readonly titulo = input('Sua academia em dia, do tatame ao caixa.');
  readonly texto = input('Matrículas, mensalidades, presença por QR Code e relatórios num só lugar.');
}
