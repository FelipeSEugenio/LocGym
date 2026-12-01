import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, computed, DestroyRef, inject, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSidenav, MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';
import { Ponteira } from '../../componentes/ponteira/ponteira';
import { AuthService } from '../../core/auth/auth.service';
import { ContextoService } from '../../core/contexto/contexto.service';
import { SeletorContexto } from '../seletor-contexto/seletor-contexto';

/** Abaixo desta largura o menu vira gaveta. */
const CELULAR = '(max-width: 899px)';

/** Layout do painel: menu grafite (a "faixa") fixo no desktop e em gaveta no celular. */
@Component({
  selector: 'app-shell-admin',
  imports: [MatToolbarModule, MatSidenavModule, MatButtonModule, MatIconModule, RouterLink, RouterLinkActive,
    RouterOutlet, SeletorContexto, Ponteira],
  template: `
    <mat-toolbar class="barra">
      @if (celular()) {
        <button mat-icon-button aria-label="Abrir menu" (click)="gaveta.toggle()"><mat-icon>menu</mat-icon></button>
      }
      <a routerLink="dashboard" class="marca"><app-ponteira [graus]="4" [altura]="9" class="logo" /> LocGym</a>
      <span class="espaco"></span>
      <app-seletor-contexto />
    </mat-toolbar>
    @if (academiaInativa()) {
      <div class="aviso" role="status">Academia inativa — somente leitura. Reative em "Academia".</div>
    }
    <mat-sidenav-container class="conteiner">
      <mat-sidenav #gaveta class="menu" [mode]="celular() ? 'over' : 'side'" [opened]="!celular()">
        <nav aria-label="Módulos do painel">
          @for (item of itens; track item.rota) {
            <a [routerLink]="item.rota" routerLinkActive="ativo">
              <mat-icon aria-hidden="true">{{ item.icone }}</mat-icon><span>{{ item.rotulo }}</span>
            </a>
          }
        </nav>
      </mat-sidenav>
      <mat-sidenav-content class="conteudo"><router-outlet /></mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: `
    .barra { --foco: #fff; --ponteira-corpo: #34363e; --mat-toolbar-container-text-color: #fff; --mat-button-text-label-text-color: #fff; --mat-icon-button-icon-color: #fff; background: var(--faixa); color: #fff; position: sticky; top: 0; z-index: 3; gap: 4px; }
    .barra button { color: #fff; }
    .marca { display: flex; align-items: center; gap: 10px; color: #fff; text-decoration: none;
      font: 800 22px/1 'Barlow Condensed', sans-serif; }
    .logo { width: 40px; }
    .espaco { flex: 1; }
    .conteiner { height: calc(100dvh - 64px); }
    .menu { --foco: #fff; width: 232px; background: var(--faixa); color: var(--faixa-texto); border-right: 0; border-radius: 0; }
    nav { display: grid; padding: 8px 0 16px; }
    nav a { display: flex; align-items: center; gap: 14px; padding: 10px 20px 10px 17px; color: var(--faixa-texto);
      text-decoration: none; border-left: 3px solid transparent; font-size: 15px; }
    nav a:hover { background: rgba(255, 255, 255, .06); color: #fff; }
    nav a.ativo { color: #fff; font-weight: 600; border-left-color: var(--ponteira); background: rgba(255, 255, 255, .08); }
    nav mat-icon { font-size: 22px; width: 22px; height: 22px; }
    .conteudo { padding: clamp(16px, 3vw, 32px); }
    .aviso { background: var(--atencao-fundo); color: var(--atencao-texto); padding: 8px 24px; }
    @media (max-width: 599px) { .conteiner { height: calc(100dvh - 56px); } }
  `,
})
export class ShellAdmin {
  readonly menu = viewChild.required<MatSidenav>('gaveta');
  readonly celular = toSignal(inject(BreakpointObserver).observe(CELULAR).pipe(map((r) => r.matches)),
    { initialValue: false });

  private readonly auth = inject(AuthService);
  private readonly contexto = inject(ContextoService);

  readonly itens = [
    { rota: 'dashboard', rotulo: 'Dashboard', icone: 'dashboard' },
    { rota: 'alunos', rotulo: 'Alunos', icone: 'group' },
    { rota: 'professores', rotulo: 'Professores', icone: 'sports_martial_arts' },
    { rota: 'planos', rotulo: 'Planos', icone: 'sell' },
    { rota: 'matriculas', rotulo: 'Matrículas', icone: 'assignment_ind' },
    { rota: 'cobrancas', rotulo: 'Cobranças', icone: 'payments' },
    { rota: 'inadimplencia', rotulo: 'Inadimplência', icone: 'report' },
    { rota: 'agenda', rotulo: 'Agenda', icone: 'calendar_month' },
    { rota: 'recepcao', rotulo: 'Recepção', icone: 'qr_code_scanner' },
    { rota: 'frequencia', rotulo: 'Frequência', icone: 'how_to_reg' },
    { rota: 'relatorios', rotulo: 'Relatórios', icone: 'bar_chart' },
    { rota: 'notificacoes', rotulo: 'Notificações', icone: 'notifications' },
    { rota: 'administradores', rotulo: 'Administradores', icone: 'admin_panel_settings' },
    { rota: 'academia', rotulo: 'Academia', icone: 'store' },
  ];

  constructor() {
    // no celular, escolher um módulo fecha a gaveta
    const sub = inject(Router).events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => {
      if (this.celular()) void this.menu().close();
    });
    inject(DestroyRef).onDestroy(() => sub.unsubscribe());
  }

  readonly academiaInativa = computed(() => {
    const ctx = this.contexto.atual();
    return this.auth.vinculos().some((v) => v.academiaId === ctx?.academiaId && v.academiaStatus === 'INATIVA');
  });
}
