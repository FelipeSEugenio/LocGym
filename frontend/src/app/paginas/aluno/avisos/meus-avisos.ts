import { Component, inject, signal } from '@angular/core';
import { mensagemDeErro } from '../../../core/api/erros';
import { Aviso, AvisosApi } from '../../../core/api/notificacoes';
import { formatarDataHora } from '../../admin/rotulos';

/** Avisos do aluno (cobranças, pagamentos, matrícula, presenças). Abrir a página marca todos como lidos. */
@Component({
  selector: 'app-meus-avisos',
  template: `
    <h2>Avisos</h2>
    @if (erro()) { <p class="erro" role="alert">{{ erro() }}</p> }
    @if (carregado() && itens().length === 0) { <p class="vazio">Nenhum aviso por enquanto.</p> }
    <ul class="lista">
      @for (a of itens(); track a.id) {
        <li [class.nao-lido]="!a.lida"><div>{{ a.mensagem }}<div class="secundario">{{ dataHora(a.criadaEm) }}</div></div>
          @if (!a.lida) { <span class="chip atencao">Novo</span> }</li>
      }
    </ul>
  `,
  styleUrl: '../portal.scss',
  styles: `.nao-lido { font-weight: 500; }`,
})
export class MeusAvisosPagina {
  private readonly api = inject(AvisosApi);
  protected readonly dataHora = formatarDataHora;
  readonly itens = signal<Aviso[]>([]);
  readonly carregado = signal(false);
  readonly erro = signal<string | null>(null);

  constructor() {
    this.api.meus(0, 50).subscribe({
      next: (r) => {
        this.itens.set(r.itens);
        this.carregado.set(true);
        if (r.naoLidos > 0) this.api.marcarLidos().subscribe();
      },
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar seus avisos.')),
    });
  }
}
