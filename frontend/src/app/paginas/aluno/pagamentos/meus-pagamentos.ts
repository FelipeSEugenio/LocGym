import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { DialogoPix } from '../../../componentes/dialogo-pix/dialogo-pix';
import { mensagemDeErro } from '../../../core/api/erros';
import { MinhaCobranca, MinhasCobrancas, PixGerado, PortalApi } from '../../../core/api/portal';
import { COR_STATUS, formatarData, formatarMoeda, ROTULO_COBRANCA, ROTULO_FORMA } from '../../admin/rotulos';

const TAMANHO = 12;

/** Situação financeira e cobranças do aluno, mais recentes primeiro. */
@Component({
  selector: 'app-meus-pagamentos',
  imports: [MatButtonModule],
  template: `
    <h2>Pagamentos</h2>
    @if (erro()) { <p class="erro" role="alert">Não foi possível carregar seus pagamentos. Tente de novo em instantes.</p> }
    @if (dados(); as d) {
      <p class="situacao" [class]="'situacao ' + resumo().classe" role="status">{{ resumo().texto }}</p>
      @if (d.itens.length === 0) {
        <p class="vazio">Nenhuma cobrança por enquanto.</p>
      } @else {
        <ul class="lista">
          @for (c of d.itens; track c.id) {
            <li>
              <div><strong>{{ moeda(c.valor) }}</strong> · vencimento {{ data(c.vencimento) }}
                <div class="secundario">Período {{ data(c.periodoInicio) }} a {{ data(c.periodoFim) }}
                  @if (c.dataPagamento) { · Paga em {{ data(c.dataPagamento) }} ({{ forma[c.forma!] }}) }</div></div>
              <span class="acoes-item">
                <span class="chip" [class]="'chip ' + cor[c.status]">{{ rotulo[c.status] }}</span>
                @if (c.id === d.situacao.proxima?.id) {
                  <button mat-flat-button (click)="pagarComPix(c)" [disabled]="gerando()">Pagar com PIX</button>
                }
              </span>
            </li>
          }
        </ul>
        <div class="paginacao">
          <button mat-button (click)="ir(pagina() - 1)" [disabled]="pagina() === 0">Anterior</button>
          <span>{{ pagina() + 1 }} de {{ paginas() }}</span>
          <button mat-button (click)="ir(pagina() + 1)" [disabled]="pagina() + 1 >= paginas()">Próxima</button>
        </div>
      }
    }
    @if (erroPix()) { <p class="erro" role="alert">{{ erroPix() }}</p> }
  `,
  styleUrl: '../portal.scss',
  styles: `
    .situacao { padding: 12px 16px; border-radius: 8px; font-weight: 500; }
    .situacao.ok { background: var(--ok-fundo); color: var(--ok-texto); }
    .situacao.atencao { background: var(--atencao-fundo); color: var(--atencao-texto); }
    .situacao.alerta { background: var(--alerta-fundo); color: var(--alerta-texto); }
    .acoes-item { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
  `,
})
export class MeusPagamentos {
  private readonly portal = inject(PortalApi);
  private readonly dialogo = inject(MatDialog);
  protected readonly rotulo = ROTULO_COBRANCA;
  protected readonly cor = COR_STATUS;
  protected readonly forma = ROTULO_FORMA;
  protected readonly data = formatarData;
  protected readonly moeda = formatarMoeda;

  readonly dados = signal<MinhasCobrancas | null>(null);
  readonly pagina = signal(0);
  readonly erro = signal(false);
  readonly erroPix = signal<string | null>(null);
  readonly gerando = signal(false);
  readonly paginas = computed(() => {
    const d = this.dados();
    return d && d.tamanho > 0 ? Math.max(1, Math.ceil(d.total / d.tamanho)) : 1;
  });

  readonly resumo = computed(() => {
    const s = this.dados()?.situacao;
    if (s?.tipo === 'ATRASADO') {
      return { classe: 'alerta', texto: `Você tem pagamento atrasado desde ${formatarData(s.vencimentoMaisAntigo)} `
        + `(${s.diasDeAtraso} ${s.diasDeAtraso === 1 ? 'dia' : 'dias'}). Procure a recepção.` };
    }
    if (s?.tipo === 'PENDENTE' && s.proxima) {
      return { classe: 'atencao', texto: `Próximo pagamento de ${formatarMoeda(s.proxima.valor)} vence em ${formatarData(s.proxima.vencimento)}.` };
    }
    return { classe: 'ok', texto: s?.proxima
      ? `Em dia. Próximo vencimento em ${formatarData(s.proxima.vencimento)}.` : 'Em dia.' };
  });

  constructor() {
    this.ir(0);
  }

  pagarComPix(c: MinhaCobranca): void {
    this.gerando.set(true);
    this.erroPix.set(null);
    this.portal.gerarPix(c.id).subscribe({
      next: (pix) => {
        this.gerando.set(false);
        this.dialogo.open<DialogoPix, PixGerado, string>(DialogoPix, { data: pix, maxWidth: '95vw' }).afterClosed()
          .subscribe((r) => { if (r === 'pago') this.ir(this.pagina()); });
      },
      error: (e) => {
        this.gerando.set(false);
        this.erroPix.set(mensagemDeErro(e, 'Não foi possível gerar o PIX.'));
      },
    });
  }

  /** A página só muda quando a resposta chega; em erro, a lista atual fica e a mensagem aparece. */
  ir(pagina: number): void {
    this.portal.cobrancas(pagina, TAMANHO).subscribe({
      next: (c) => {
        this.dados.set(c);
        this.pagina.set(pagina);
        this.erro.set(false);
      },
      error: () => this.erro.set(true),
    });
  }
}
