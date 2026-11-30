import { HorarioPortal } from '../../core/api/portal';
import { diaDaSemanaIso, proximaAula } from './proxima-aula';

const h = (diaSemana: number, inicio: string, fim: string, tipo = 'Gi'): HorarioPortal =>
  ({ diaSemana, inicio, fim, tipo, professorNome: 'Rafael' });

describe('proximaAula', () => {
  // 2026-11-23 é uma segunda-feira; 2026-11-29, um domingo.
  it('diaDaSemanaIsoDeUmaData', () => {
    expect(diaDaSemanaIso('2026-11-23')).toBe(1);
    expect(diaDaSemanaIso('2026-11-29')).toBe(7);
  });

  it('mesmoDiaMaisTarde', () => {
    const r = proximaAula([h(1, '07:00', '08:00'), h(1, '19:00', '20:00', 'Noite')], { data: '2026-11-23', hora: '12:00' });
    expect(r).toEqual({ horario: h(1, '19:00', '20:00', 'Noite'), data: '2026-11-23' });
  });

  it('aulaEmAndamentoAindaConta', () => {
    const r = proximaAula([h(1, '19:00', '20:00')], { data: '2026-11-23', hora: '19:30' });
    expect(r?.data).toBe('2026-11-23');
  });

  it('aulaEncerradaPassaParaOProximoDiaComAula', () => {
    const r = proximaAula([h(1, '19:00', '20:00'), h(3, '07:00', '08:00')], { data: '2026-11-23', hora: '20:00' });
    expect(r).toEqual({ horario: h(3, '07:00', '08:00'), data: '2026-11-25' });
  });

  it('domingoANoiteVaiParaSegunda', () => {
    const r = proximaAula([h(1, '07:00', '08:00')], { data: '2026-11-29', hora: '22:00' });
    expect(r?.data).toBe('2026-11-30');
  });

  it('soAulaDeHojeJaEncerradaVoltaNaSemanaSeguinte', () => {
    const r = proximaAula([h(1, '07:00', '08:00')], { data: '2026-11-23', hora: '09:00' });
    expect(r?.data).toBe('2026-11-30');
  });

  it('semHorariosDevolveNulo', () => {
    expect(proximaAula([], { data: '2026-11-23', hora: '09:00' })).toBeNull();
  });
});
