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
    .cartao { height: 100%; }
    .titulo { font-size: 14px; opacity: .75; }
    .valor { font-size: 32px; font-weight: 600; margin: 4px 0; font-variant-numeric: tabular-nums; }
    .detalhe { font-size: 13px; opacity: .75; }
    .ver { display: inline-block; margin-top: 8px; font-size: 13px; }
    .alerta .valor { color: var(--mat-sys-error, #b3261e); }
  `,
})
export class CartaoIndicador {
  readonly titulo = input.required<string>();
  readonly valor = input.required<string | number>();
  readonly detalhe = input<string | null>(null);
  readonly link = input<string | null>(null);
  readonly alerta = input(false);
}
