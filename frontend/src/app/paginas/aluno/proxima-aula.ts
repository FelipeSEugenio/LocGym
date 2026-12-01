import { HorarioPortal } from '../../core/api/portal';
import { somarDias } from '../../core/tempo/hoje';

/** Dia da semana ISO (1 = segunda … 7 = domingo) de uma data AAAA-MM-DD, sem fuso. */
export function diaDaSemanaIso(iso: string): number {
  const [a, m, d] = iso.split('-').map(Number);
  const dia = new Date(Date.UTC(a, m - 1, d)).getUTCDay();
  return dia === 0 ? 7 : dia;
}

/**
 * Próxima aula da grade a partir de agora (data e hora de São Paulo): hoje, uma aula ainda não encerrada (inclusive
 * em andamento); senão a primeira dos dias seguintes, até a mesma semana que vem.
 */
export function proximaAula(horarios: HorarioPortal[], agora: { data: string; hora: string }):
  { horario: HorarioPortal; data: string } | null {
  const ordenados = [...horarios].sort((a, b) => a.inicio.localeCompare(b.inicio));
  for (let deslocamento = 0; deslocamento <= 7; deslocamento++) {
    const data = somarDias(agora.data, deslocamento);
    const dia = diaDaSemanaIso(data);
    const candidata = ordenados.find((h) => h.diaSemana === dia && (deslocamento > 0 || h.fim > agora.hora));
    if (candidata) return { horario: candidata, data };
  }
  return null;
}
