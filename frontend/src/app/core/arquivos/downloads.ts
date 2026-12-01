import { Injectable } from '@angular/core';

/** Entrega um arquivo gerado no navegador para o usuário salvar. */
@Injectable({ providedIn: 'root' })
export class Downloads {
  salvar(conteudo: Blob, nome: string): void {
    const url = URL.createObjectURL(conteudo);
    const link = document.createElement('a');
    link.href = url;
    link.download = nome;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
}
