import { Component, DestroyRef, inject, signal } from '@angular/core';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatToolbarModule } from '@angular/material/toolbar';
import { Ponteira } from '../../componentes/ponteira/ponteira';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { AvisosApi } from '../../core/api/notificacoes';
import { SeletorContexto } from '../seletor-contexto/seletor-contexto';

/** Layout mobile-first do portal do aluno: abas no topo no desktop, barra inferior no celular. */
@Component({
  selector: 'app-shell-aluno',
  imports: [Ponteira, MatToolbarModule, MatBadgeModule, MatButtonModule, MatIconModule, RouterLink, RouterLinkActive, RouterOutlet, SeletorContexto],
  template: `
    <mat-toolbar class="barra">
      <span class="marca"><app-ponteira [graus]="4" [altura]="9" class="logo" /> LocGym</span>
      <span class="espaco"></span>
      <a mat-icon-button routerLink="avisos" [attr.aria-label]="naoLidos() ? 'Avisos: ' + naoLidos() + ' novos' : 'Avisos'">
        <mat-icon [matBadge]="naoLidos() || null" matBadgeColor="warn" matBadgeSize="small" aria-hidden="true">notifications</mat-icon></a>
      <a mat-icon-button routerLink="meus-dados" aria-label="Meus dados"><mat-icon>person</mat-icon></a>
      <app-seletor-contexto />
    </mat-toolbar>
    <nav class="abas" aria-label="Portal do aluno">
      @for (item of menu; track item.rota) {
        <a [routerLink]="item.rota" routerLinkActive="ativo" [attr.aria-label]="item.rotulo">
          <mat-icon aria-hidden="true">{{ item.icone }}</mat-icon><span>{{ item.rotulo }}</span>
        </a>
      }
    </nav>
    <main class="conteudo"><router-outlet /></main>
  `,
  styles: `
    .barra { --foco: #fff; --ponteira-corpo: #34363e; --mat-toolbar-container-text-color: #fff; --mat-button-text-label-text-color: #fff; --mat-icon-button-icon-color: #fff; background: var(--faixa); color: #fff; }
    .barra a, .barra button { color: #fff; }
    .marca { display: flex; align-items: center; gap: 10px; font: 800 22px/1 'Barlow Condensed', sans-serif; }
    .logo { width: 40px; }
    .espaco { flex: 1; }
    .conteudo { padding: 16px; max-width: 720px; margin: 0 auto; }
    .abas { display: flex; gap: 4px; padding: 8px 16px; max-width: 720px; margin: 0 auto; flex-wrap: wrap; }
    .abas a { text-decoration: none; color: inherit; padding: 6px 10px; display: flex; align-items: center; gap: 6px;
      border-bottom: 2px solid transparent; }
    .abas mat-icon { font-size: 20px; width: 20px; height: 20px; }
    .abas .ativo { font-weight: 600; border-bottom-color: currentColor; }
    @media (max-width: 599px) {
      .conteudo { padding-bottom: 88px; }
      .abas { position: fixed; bottom: 0; left: 0; right: 0; max-width: none; margin: 0; padding: 4px 0;
        justify-content: space-around; flex-wrap: nowrap; z-index: 10; gap: 0;
        background: var(--mat-sys-surface, #fff); box-shadow: 0 -1px 4px rgba(0, 0, 0, .15); }
      .abas a { flex-direction: column; gap: 2px; font-size: 11px; padding: 6px 2px; flex: 1; border-bottom: 0;
        min-height: 48px; justify-content: center; }
      .abas .ativo { color: var(--mat-sys-primary, #3f51b5); }
    }
  `,
})
export class ShellAluno {
  private readonly avisos = inject(AvisosApi);
  readonly naoLidos = signal(0);

  constructor() {
    this.contarAvisos();
    const sub = inject(Router).events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => this.contarAvisos());
    inject(DestroyRef).onDestroy(() => sub.unsubscribe());
  }

  private contarAvisos(): void {
    this.avisos.meus(0, 1).subscribe({ next: (r) => this.naoLidos.set(r.naoLidos), error: () => this.naoLidos.set(0) });
  }

  readonly menu = [
    { rota: 'inicio', rotulo: 'Início', icone: 'home' },
    { rota: 'plano', rotulo: 'Plano', icone: 'card_membership' },
    { rota: 'pagamentos', rotulo: 'Pagamentos', icone: 'payments' },
    { rota: 'horarios', rotulo: 'Horários', icone: 'calendar_month' },
    { rota: 'frequencia', rotulo: 'Frequência', icone: 'how_to_reg' },
    { rota: 'meu-qr', rotulo: 'QR Code', icone: 'qr_code_2' },
  ];
}
