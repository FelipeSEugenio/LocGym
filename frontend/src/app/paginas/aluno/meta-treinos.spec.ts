import { META_TREINOS, metaDoMes } from './meta-treinos';

describe('metaDoMes', () => {
  it('umGrauACadaTresTreinosAteQuatro', () => {
    expect(META_TREINOS).toBe(12);
    expect(metaDoMes(0)).toEqual({ graus: 0, faltam: 12, completa: false });
    expect(metaDoMes(2)).toEqual({ graus: 0, faltam: 10, completa: false });
    expect(metaDoMes(3)).toEqual({ graus: 1, faltam: 9, completa: false });
    expect(metaDoMes(11)).toEqual({ graus: 3, faltam: 1, completa: false });
    expect(metaDoMes(12)).toEqual({ graus: 4, faltam: 0, completa: true });
    expect(metaDoMes(20)).toEqual({ graus: 4, faltam: 0, completa: true });
  });
});
