import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, EMPTY, interval, switchMap } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import QRCode from 'qrcode';
import { mensagemDeErro } from '../../core/api/erros';
import { PixGerado, PortalApi } from '../../core/api/portal';
import { formatarDataHora, formatarMoeda } from '../../paginas/admin/rotulos';

const CONSULTA_MS = 5_000;

/** PIX da cobrança: QR, "copia e cola" e, na demonstração, um botão que simula a confirmação do banco. */
@Component({
  selector: 'app-dialogo-pix',
  imports: [MatDialogModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>Pagar com PIX — {{ moeda(pix.valor) }}</h2>
    <mat-dialog-content>
      <div class="qr" [innerHTML]="svg()"></div>
      <label for="copia">PIX copia e cola</label>
      <textarea id="copia" readonly rows="4" [value]="pix.copiaECola"></textarea>
      @if (expirado()) {
        <p class="erro" role="alert">Este PIX expirou. Feche e gere outro.</p>
      } @else {
        <p class="dica">Válido até {{ dataHora(pix.expiraEm) }}. Esta janela fecha sozinha quando o pagamento for confirmado.</p>
      }
      @if (copiado()) { <p class="ok" role="status">Código copiado.</p> }
      @if (erro()) { <p class="erro" role="alert">{{ erro() }}</p> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Fechar</button>
      @if (pix.simulavel) {
        <button mat-stroked-button (click)="simular()" [disabled]="simulando()">Simular pagamento (demonstração)</button>
      }
      <button mat-flat-button (click)="copiar()">Copiar código</button>
    </mat-dialog-actions>
  `,
  styles: `
    .qr { width: min(240px, 70vw); margin: 0 auto 12px; background: #fff; padding: 8px; }
    .qr :is(svg) { width: 100%; height: auto; display: block; }
    textarea { width: 100%; font-family: monospace; font-size: 12px; box-sizing: border-box; }
    .dica { font-size: .85em; opacity: .75; }
    .ok { color: var(--ok-texto); }
    .erro { color: var(--alerta-texto); }
  `,
})
export class DialogoPix {
  readonly pix = inject<PixGerado>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<DialogoPix, string>);
  private readonly api = inject(PortalApi);
  private readonly sanitizer = inject(DomSanitizer);
  protected readonly moeda = formatarMoeda;
  protected readonly dataHora = formatarDataHora;

  readonly svg = signal<SafeHtml>('');
  readonly copiado = signal(false);
  readonly simulando = signal(false);
  readonly erro = signal<string | null>(null);
  readonly expirado = signal(false);

  constructor() {
    // consulta a situação a cada 5 s enquanto a janela estiver aberta (para sozinho ao fechar)
    interval(CONSULTA_MS).pipe(
      switchMap(() => this.api.statusPix(this.pix.idExterno).pipe(catchError(() => EMPTY))),
      takeUntilDestroyed(),
    ).subscribe(({ status }) => {
      if (status === 'PAGO') this.ref.close('pago');
      else if (status === 'EXPIRADO') this.expirado.set(true);
    });
    void QRCode.toString(this.pix.copiaECola, { type: 'svg', margin: 1 })
      .then((s) => this.svg.set(this.sanitizer.bypassSecurityTrustHtml(s)));
  }

  copiar(): void {
    void navigator.clipboard?.writeText(this.pix.copiaECola).then(() => this.copiado.set(true));
  }

  simular(): void {
    this.simulando.set(true);
    this.api.simularPagamento(this.pix.idExterno).subscribe({
      next: () => this.ref.close('pago'),
      error: (e) => {
        this.simulando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível simular o pagamento.'));
      },
    });
  }
}
