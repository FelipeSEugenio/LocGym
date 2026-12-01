/** Meta de treinos do mês: 12 treinos = 4 graus na ponteira (1 grau a cada 3 treinos). */
export const META_TREINOS = 12;
const TREINOS_POR_GRAU = META_TREINOS / 4;

export function metaDoMes(treinos: number): { graus: number; faltam: number; completa: boolean } {
  const t = Math.max(0, Math.trunc(treinos));
  return {
    graus: Math.min(4, Math.floor(t / TREINOS_POR_GRAU)),
    faltam: Math.max(0, META_TREINOS - t),
    completa: t >= META_TREINOS,
  };
}
