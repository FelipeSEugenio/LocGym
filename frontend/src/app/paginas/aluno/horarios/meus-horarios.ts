import { Component, computed, inject, signal } from '@angular/core';
import { HorarioPortal, PortalApi } from '../../../core/api/portal';
import { hojeEmSaoPaulo } from '../../../core/tempo/hoje';
import { ROTULO_DIA_SEMANA } from '../../admin/rotulos';
import { diaDaSemanaIso } from '../proxima-aula';

/** Grade semanal da academia, por dia, com o dia de hoje em destaque. */
@Component({
  selector: 'app-meus-horarios',
  template: `
    <h2>Horários</h2>
    @if (erro()) { <p class="erro" role="alert">Não foi possível carregar a grade de horários. Tente de novo em instantes.</p> }
    @if (carregado() && !erro() && dias().length === 0) {
      <p class="vazio">A academia ainda não publicou a grade de horários.</p>
    }
    @for (d of dias(); track d.dia) {
      <section class="dia" [class.hoje]="d.dia === hoje()">
        <h3>{{ rotuloDia[d.dia] }}@if (d.dia === hoje()) { · hoje }</h3>
        <ul class="lista">
          @for (h of d.horarios; track $index) {
            <li><div><strong>{{ h.inicio }}–{{ h.fim }}</strong> {{ h.tipo }}</div>
              <span class="secundario">{{ h.professorNome }}</span></li>
          }
        </ul>
      </section>
    }
  `,
  styleUrl: '../portal.scss',
  styles: `
    .dia { margin-bottom: 12px; padding: 4px 12px; border-radius: 8px; }
    .dia h3 { margin: 8px 0 0; font-size: 16px; }
    .dia.hoje { background: var(--mat-sys-primary-container, #e8eaf6); }
  `,
})
export class MeusHorarios {
  private readonly portal = inject(PortalApi);
  protected readonly rotuloDia = ROTULO_DIA_SEMANA;

  readonly hoje = signal(diaDaSemanaIso(hojeEmSaoPaulo()));
  readonly horarios = signal<HorarioPortal[]>([]);
  readonly carregado = signal(false);
  readonly erro = signal(false);

  readonly dias = computed(() => [1, 2, 3, 4, 5, 6, 7]
    .map((dia) => ({ dia, horarios: this.horarios().filter((h) => h.diaSemana === dia) }))
    .filter((d) => d.horarios.length > 0));

  constructor() {
    this.portal.horarios().subscribe({
      next: (h) => {
        this.horarios.set(h);
        this.carregado.set(true);
      },
      error: () => this.erro.set(true),
    });
  }
}
