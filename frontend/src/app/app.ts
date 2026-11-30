import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { AvisoAtualizacao } from './componentes/aviso-atualizacao/aviso-atualizacao';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  template: '<router-outlet />',
})
export class App {
  constructor() {
    inject(AvisoAtualizacao).iniciar();
  }
}
