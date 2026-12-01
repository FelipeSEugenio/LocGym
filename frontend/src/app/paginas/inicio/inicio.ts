import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { Ponteira } from '../../componentes/ponteira/ponteira';
import { PublicoApi } from '../../core/api/publico';
import { AuthService } from '../../core/auth/auth.service';
import { rotaInicial } from '../../core/auth/navegacao';
import { ContextoService } from '../../core/contexto/contexto.service';
import { SaudeService } from '../../core/saude/saude.service';

/** Página pública: o que o LocGym faz, entrada e, no perfil demo, os logins de demonstração. */
@Component({
  selector: 'app-inicio',
  imports: [MatButtonModule, MatIconModule, RouterLink, Ponteira],
  templateUrl: './inicio.html',
  styleUrl: './inicio.scss',
})
export class Inicio {
  protected readonly senhaDemo = 'demo1234';
  protected readonly estado = toSignal(inject(SaudeService).verificar(), { initialValue: null });
  protected readonly logins = toSignal(inject(PublicoApi).demonstracao().pipe(
    map((r) => r.logins), catchError(() => of([]))), { initialValue: [] });

  constructor() {
    const auth = inject(AuthService);
    if (auth.autenticado()) {
      void inject(Router).navigateByUrl(rotaInicial(auth.usuario(), auth.vinculos(), inject(ContextoService).atual()));
    }
  }
}
