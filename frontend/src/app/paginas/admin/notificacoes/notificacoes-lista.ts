import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { mensagemDeErro } from '../../../core/api/erros';
import { Notificacao, NotificacoesApi, StatusNotificacao } from '../../../core/api/notificacoes';
import { COR_NOTIFICACAO, formatarDataHora, ROTULO_CANAL, ROTULO_STATUS_NOTIFICACAO, ROTULO_TIPO_NOTIFICACAO } from '../rotulos';

const TAMANHO = 20;

/** Avisos enviados aos alunos (portal e WhatsApp), com reenvio dos que falharam. */
@Component({
  selector: 'app-notificacoes-lista',
  imports: [MatButtonModule, MatButtonToggleModule],
  template: `
    <header class="topo"><h2>Notificações</h2></header>
    <p class="nota">Avisos gerados a partir dos eventos (cobranças, pagamentos, matrículas e presenças). Os de WhatsApp só
      saem se a academia ligar a opção em "Academia" e o servidor tiver credenciais; sem elas, ficam registrados no log.</p>
    <div class="filtros">
      <mat-button-toggle-group [value]="status()" (change)="filtrar($event.value)" aria-label="Filtrar por situação">
        @for (f of filtros; track f.rotulo) { <mat-button-toggle [value]="f.valor">{{ f.rotulo }}</mat-button-toggle> }
      </mat-button-toggle-group>
    </div>
    @if (erro()) { <p class="erro" role="alert">{{ erro() }}</p> }
    <table class="tabela">
      <thead><tr><th>Quando</th><th>Aluno</th><th>Aviso</th><th>Canal</th><th>Situação</th><th></th></tr></thead>
      <tbody>
        @for (n of itens(); track n.id) {
          <tr>
            <td>{{ dataHora(n.criadaEm) }}</td>
            <td>{{ n.alunoNome }}</td>
            <td>{{ tipo[n.tipo] }}<div class="secundario">{{ n.mensagem }}</div></td>
            <td>{{ canal[n.canal] }}@if (n.destino) { <div class="secundario">{{ n.destino }}</div> }</td>
            <td><span class="chip" [class]="'chip ' + cor[n.status]">{{ rotulo[n.status] }}</span>
              @if (n.ultimoErro) { <div class="secundario erro">{{ n.ultimoErro }}</div> }</td>
            <td>@if (n.status === 'FALHOU') { <button mat-button (click)="reenviar(n)">Reenviar</button> }</td>
          </tr>
        } @empty { <tr><td colspan="6">Nenhuma notificação.</td></tr> }
      </tbody>
    </table>
    @if (total() > tamanho) {
      <div class="paginacao">
        <button mat-button [disabled]="pagina() === 0" (click)="irPara(pagina() - 1)">Anterior</button>
        <span>Página {{ pagina() + 1 }} de {{ paginas() }}</span>
        <button mat-button [disabled]="pagina() + 1 >= paginas()" (click)="irPara(pagina() + 1)">Próxima</button>
      </div>
    }
  `,
  styleUrl: '../listas.scss',
  styles: `
    .tabela { border-collapse: collapse; }
    .tabela th, .tabela td { text-align: left; padding: 8px; border-bottom: 1px solid rgba(0, 0, 0, .08); vertical-align: top; }
    .secundario { font-size: .85em; opacity: .75; }
    .nota { opacity: .8; max-width: 900px; }
  `,
})
export class NotificacoesLista {
  private readonly api = inject(NotificacoesApi);
  protected readonly rotulo = ROTULO_STATUS_NOTIFICACAO;
  protected readonly cor = COR_NOTIFICACAO;
  protected readonly canal = ROTULO_CANAL;
  protected readonly tipo = ROTULO_TIPO_NOTIFICACAO;
  protected readonly dataHora = formatarDataHora;
  readonly tamanho = TAMANHO;
  readonly filtros: { rotulo: string; valor: StatusNotificacao | null }[] = [
    { rotulo: 'Todas', valor: null }, { rotulo: 'Pendentes', valor: 'PENDENTE' }, { rotulo: 'Enviadas', valor: 'ENVIADA' },
    { rotulo: 'Falharam', valor: 'FALHOU' }, { rotulo: 'Descartadas', valor: 'DESCARTADA' },
  ];

  readonly itens = signal<Notificacao[]>([]);
  readonly status = signal<StatusNotificacao | null>(null);
  readonly pagina = signal(0);
  readonly total = signal(0);
  readonly erro = signal<string | null>(null);

  constructor() {
    this.irPara(0);
  }

  paginas(): number {
    return Math.max(1, Math.ceil(this.total() / TAMANHO));
  }

  filtrar(status: StatusNotificacao | null): void {
    this.status.set(status);
    this.irPara(0);
  }

  irPara(pagina: number): void {
    this.pagina.set(pagina);
    this.api.listar({ status: this.status(), canal: null, pagina, tamanho: TAMANHO }).subscribe({
      next: (p) => {
        this.itens.set(p.itens);
        this.total.set(p.total);
        this.erro.set(null);
      },
      error: (e) => this.erro.set(mensagemDeErro(e)),
    });
  }

  reenviar(n: Notificacao): void {
    this.api.reenviar(n.id).subscribe({
      next: () => this.irPara(this.pagina()),
      error: (e) => this.erro.set(mensagemDeErro(e)),
    });
  }
}
