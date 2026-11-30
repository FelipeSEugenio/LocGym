import { inject, Injectable } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { SwUpdate, VersionReadyEvent } from '@angular/service-worker';
import { filter } from 'rxjs';

/** PWA: quando o service worker baixa uma versão nova, oferece "Atualizar" (ativa e recarrega a página). */
@Injectable({ providedIn: 'root' })
export class AvisoAtualizacao {
  private readonly sw = inject(SwUpdate);
  private readonly snack = inject(MatSnackBar);

  /** Substituível nos testes (jsdom não recarrega página). */
  recarregar: () => void = () => document.location.reload();

  iniciar(): void {
    if (!this.sw.isEnabled) return;
    this.sw.versionUpdates.pipe(filter((e): e is VersionReadyEvent => e.type === 'VERSION_READY')).subscribe(() => {
      this.snack.open('Nova versão disponível', 'Atualizar').onAction().subscribe(() => {
        void this.sw.activateUpdate().then(() => this.recarregar());
      });
    });
  }
}
