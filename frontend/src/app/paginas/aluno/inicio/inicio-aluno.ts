import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { RouterLink } from '@angular/router';
import { Ponteira } from '../../../componentes/ponteira/ponteira';
import { mensagemDeErro } from '../../../core/api/erros';
import { metaDoMes, META_TREINOS } from '../meta-treinos';
import { AlunosApi } from '../../../core/api/cadastros';
import { HorarioPortal, MinhasCobrancas, MinhasMatriculas, PortalApi } from '../../../core/api/portal';
import { agoraEmSaoPaulo, hojeEmSaoPaulo, somarDias } from '../../../core/tempo/hoje';
import { formatarData, formatarMoeda, ROTULO_DIA_SEMANA, ROTULO_MATRICULA } from '../../admin/rotulos';
import { diaDaSemanaIso, proximaAula } from '../proxima-aula';

/** Início do portal: matrícula, situação financeira, treinos nos últimos 30 dias e próxima aula. */
@Component({
  selector: 'app-inicio-aluno',
  imports: [MatCardModule, MatButtonModule, RouterLink, Ponteira],
  template: `
    <h2>Olá, {{ primeiroNome() }}</h2>
    @if (erro()) { <p class="erro" role="alert">{{ erro() }}</p> }
    @if (matriculas(); as m) {
      <mat-card appearance="outlined" class="cartao">
        <mat-card-content>
          @if (m.vigente; as v) {
            <div class="linha-info"><strong>Plano {{ v.planoNome }}</strong>
              <span class="chip" [class]="'chip ' + (v.status === 'ATIVA' ? 'ok' : 'atencao')">{{ rotuloMatricula[v.status] }}</span></div>
            <div class="linha-info"><span class="rotulo">Vencimento</span><span>{{ data(v.vigenteAte) }}</span></div>
          } @else {
            <p class="vazio">Você não tem matrícula ativa. Fale com a recepção da academia.</p>
          }
          @if (situacao(); as s) {
            <p class="situacao" [class]="'situacao ' + s.classe" role="status">{{ s.texto }}</p>
          }
        </mat-card-content>
      </mat-card>
    }
    <mat-card appearance="outlined" class="cartao meta">
      <mat-card-content>
        <div class="linha-info"><strong>Treinos neste mês</strong>
          <span>{{ treinos() ?? '—' }} de {{ metaTotal }}</span></div>
        <app-ponteira [graus]="meta().graus" [altura]="18" [destaque]="0.55" />
        <p class="rotulo">{{ meta().completa ? 'Meta do mês completa. Oss!' : (meta().faltam === 1 ? 'Falta 1 treino' : 'Faltam ' + meta().faltam + ' treinos') + ' para fechar o mês' }}</p>
      </mat-card-content>
    </mat-card>
    <div class="blocos">
      <mat-card appearance="outlined"><mat-card-content>
        @if (proxima(); as p) {
          <div class="numero pequeno">{{ p.quando }}</div><div class="rotulo">{{ p.tipo }}</div>
        } @else {
          <div class="numero pequeno">—</div><div class="rotulo">sem aulas na grade</div>
        }
      </mat-card-content></mat-card>
    </div>
    <a mat-flat-button class="qr" routerLink="../meu-qr">Mostrar meu QR Code</a>
  `,
  styleUrl: '../portal.scss',
  styles: `
    .situacao { margin: 12px 0 0; font-weight: 600; padding: 8px 12px; border-radius: 8px; }
    .situacao.alerta { background: var(--alerta-fundo); }
    .situacao.atencao { background: var(--atencao-fundo); }
    .situacao.ok { padding: 0; }
    .meta app-ponteira { margin: 12px 0 8px; }
    .meta .rotulo { margin: 0; }
    .situacao.ok { color: var(--ok-texto); }
    .situacao.atencao { color: var(--atencao-texto); }
    .situacao.alerta { color: var(--alerta-texto); }
    .blocos { display: grid; grid-template-columns: minmax(0, 1fr); gap: 12px; margin-bottom: 16px; }
    .numero { font-size: 28px; font-weight: 600; }
    .numero.pequeno { font-size: 18px; }
    .rotulo { opacity: .7; font-size: 14px; }
    .qr { width: 100%; height: 48px; }
  `,
})
export class InicioAluno {
  private readonly portal = inject(PortalApi);
  private readonly alunos = inject(AlunosApi);

  protected readonly rotuloMatricula = ROTULO_MATRICULA;
  protected readonly data = formatarData;

  readonly nome = signal<string | null>(null);
  readonly matriculas = signal<MinhasMatriculas | null>(null);
  readonly cobrancas = signal<MinhasCobrancas | null>(null);
  readonly treinos = signal<number | null>(null);
  readonly erro = signal<string | null>(null);
  protected readonly metaTotal = META_TREINOS;
  readonly meta = computed(() => metaDoMes(this.treinos() ?? 0));
  readonly horarios = signal<HorarioPortal[]>([]);

  readonly primeiroNome = computed(() => this.nome()?.split(' ')[0] ?? '');

  readonly situacao = computed(() => {
    const s = this.cobrancas()?.situacao;
    if (!s) return null;
    switch (s.tipo) {
      case 'ATRASADO':
        return { classe: 'alerta', texto: `Atrasado há ${s.diasDeAtraso} ${s.diasDeAtraso === 1 ? 'dia' : 'dias'}`
          + (s.proxima ? ` — ${formatarMoeda(s.proxima.valor)}` : '') };
      case 'PENDENTE':
        return { classe: 'atencao', texto: s.proxima
          ? `Pagamento de ${formatarMoeda(s.proxima.valor)} vence em ${formatarData(s.proxima.vencimento)}` : 'Pagamento pendente' };
      default:
        return { classe: 'ok', texto: 'Em dia' };
    }
  });

  readonly proxima = computed(() => {
    const hoje = hojeEmSaoPaulo();
    const p = proximaAula(this.horarios(), { data: hoje, hora: agoraEmSaoPaulo() });
    if (!p) return null;
    const dia = p.data === hoje ? 'Hoje' : p.data === somarDias(hoje, 1) ? 'Amanhã'
      : ROTULO_DIA_SEMANA[diaDaSemanaIso(p.data)].slice(0, 3);
    return { quando: `${dia} ${p.horario.inicio}`, tipo: p.horario.tipo };
  });

  constructor() {
    const falhou = (e: unknown) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar suas informações agora.'));
    this.alunos.meusDados().subscribe({ next: (a) => this.nome.set(a.nome), error: falhou });
    this.portal.matriculas().subscribe({ next: (m) => this.matriculas.set(m), error: falhou });
    this.portal.cobrancas(0, 1).subscribe({ next: (c) => this.cobrancas.set(c), error: falhou });
    this.portal.horarios().subscribe({ next: (h) => this.horarios.set(h), error: falhou });
    const hoje = hojeEmSaoPaulo();
    this.portal.checkins({ de: hoje.slice(0, 8) + '01', ate: hoje, pagina: 0, tamanho: 1 })
      .subscribe({ next: (c) => this.treinos.set(c.resumo.total), error: falhou });
  }
}
