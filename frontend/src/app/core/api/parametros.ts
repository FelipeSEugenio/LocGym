import { HttpParams } from '@angular/common/http';

/** Query string sem os valores vazios (nulo, indefinido ou texto vazio). */
export function parametros(valores: object): HttpParams {
  let p = new HttpParams();
  for (const [chave, valor] of Object.entries(valores)) {
    if (valor !== null && valor !== undefined && valor !== '') {
      p = p.set(chave, String(valor));
    }
  }
  return p;
}
