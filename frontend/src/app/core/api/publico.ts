import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface LoginDemo { email: string; papel: string; descricao: string }

/** Rotas públicas (sem login). */
@Injectable({ providedIn: 'root' })
export class PublicoApi {
  private readonly http = inject(HttpClient);

  /** Só existe com o perfil demo no backend; fora dele, 404. */
  demonstracao(): Observable<{ logins: LoginDemo[] }> {
    return this.http.get<{ logins: LoginDemo[] }>('/api/v1/publico/demonstracao');
  }
}
