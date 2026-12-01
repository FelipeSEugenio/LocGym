import { Component, input } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { RouterLink } from '@angular/router';

/** Número de destaque do dashboard, com detalhe opcional e link para a tela correspondente. */
@Component({
  selector: 'app-cartao-indicador',
  imports: [MatCardModule, RouterLink],
  template: `
    <mat-card appearance="outlined" class="cartao" [class.alerta]="alerta()">
      <mat-card-content>
        <div class="titulo">{{ titulo() }}</div>
        <div class="valor">{{ valor() }}</div>
        @if (detalhe()) { <div class="detalhe">{{ detalhe() }}</div> }
        @if (link()) { <a [routerLink]="link()" class="ver">Ver detalhes</a> }
      </mat-card-content>
    </mat-card>
  `,
  styles: `
    .cartao { height: 100%; border-radius: 4px 4px 10px 10px; border-top: 3px solid var(--mat-sys-on-surface); }
    .titulo { font: 500 15px/1.3 Barlow, sans-serif; letter-spacing: 0; color: var(--texto-suave); }
    .valor { font: 800 clamp(30px, 3vw, 40px)/1.05 'Barlow Condensed', sans-serif; margin: 6px 0 4px;
      font-variant-numeric: tabular-nums; }
    .detalhe { font-size: 14px; color: var(--texto-suave); }
    .ver { display: inline-block; margin-top: 10px; font-size: 14px; color: var(--mat-sys-primary); font-weight: 600; }
    .alerta { border-top-color: var(--ponteira); }
    .alerta .valor { color: var(--alerta-texto); }
  `,
})
export class CartaoIndicador {
  readonly titulo = input.required<string>();
  readonly valor = input.required<string | number>();
  readonly detalhe = input<string | null>(null);
  readonly link = input<string | null>(null);
  readonly alerta = input(false);
}
